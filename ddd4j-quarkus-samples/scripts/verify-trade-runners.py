#!/usr/bin/env python3
"""依次启动八个 Quarkus fast-jar 并校验真实 HTTP 交易与权限。"""

import argparse
import json
import os
import re
import secrets
import subprocess
import tempfile
import time
from pathlib import Path

from trade_mysql import STORES, isolated_env, java, mysql, runner
from urllib.error import HTTPError
from urllib.request import ProxyHandler, Request, build_opener

HTTP = build_opener(ProxyHandler({}))
SESSION_HEADERS = {"satoken": "satoken", "shiro": "X-Session-Id"}
MYSQL_HOSTS = STORES
HOSTS = ("panache", "cqrs", *SESSION_HEADERS, *MYSQL_HOSTS)
GOODS = {"shopId": 7, "spuName": "茶礼", "skuCode": "tea-a", "skuName": "单盒", "salePriceCent": 1250}
ORDER = {"shopId": 7, "items": [{"skuCode": "tea-a", "quantity": 2}]}


def require(value, message):
    if not value:
        raise RuntimeError(message)


def request(base, method, path, expected, headers, body=None):
    data = None if body is None else json.dumps(body).encode()
    req = Request(base + path, data, {"Content-Type": "application/json", **headers}, method=method)
    try:
        response = HTTP.open(req, timeout=15)
    except HTTPError as failure:
        response = failure
    with response:
        require(response.status == expected, f"{method} {path} returned {response.status}, expected {expected}")
        if 200 <= expected < 300 and expected != 204:
            return json.loads(response.read())
        return None


def check(base, host, writer_key, reader_key):
    prefix = "/api" if host == "panache" or host in MYSQL_HOSTS else "/orders/trade"
    goods = prefix + "/goods/tea"
    order = prefix + "/orders/A1"
    headers = {"X-Tenant-Id": "east"}
    session = SESSION_HEADERS.get(host)
    if session:
        request(base, "GET", goods, 401, headers)
        request(base, "POST", "/auth/login", 415, {"Content-Type": "text/plain"}, "alice")
        for user, key in (("bob", reader_key), ("alice", writer_key)):
            result = request(base, "POST", "/auth/login", 200, {}, {"username": user, "password": key})
            require(result.get("token"), "login returned no session")
            headers[session] = result["token"]
            identity = request(base, "GET", "/auth/me", 200, headers)
            require(identity.get("loginId") == user, "unexpected session identity")
            permission = request(base, "GET", "/auth/check/permission?permission=trade%3Awrite", 200, headers)
            require(permission.get("has") == (user == "alice"), "unexpected write permission")
            if user == "bob":
                request(base, "POST", goods, 403, headers, GOODS)
                request(base, "POST", "/auth/logout", 204, headers)
                headers.pop(session)
        request(base, "GET", goods, 403, {**headers, "X-Tenant-Id": "west"})
    created = request(base, "POST", goods, 201, headers, GOODS)
    require(created["skus"][0]["salePriceCent"] == 1250, "unexpected SKU")
    placed = request(base, "POST", order, 201, headers, ORDER)
    require(placed["grossAmountCent"] == 2500, "incorrect total")
    request(base, "POST", prefix + "/goods/coffee", 201, headers,
            {**GOODS, "spuName": "咖啡", "skuCode": "coffee-a"})
    new_sku = {"skuCode": "tea-b", "skuName": "礼盒", "salePriceCent": 1800}
    request(base, "POST", goods + "/skus", 409, headers,
            {"skus": [new_sku, {**new_sku, "skuCode": "coffee-a"}]})
    unchanged = request(base, "GET", goods, 200, headers)
    require([item["skuCode"] for item in unchanged["skus"]] == ["tea-a"], "partial SKU batch persisted")
    request(base, "POST", goods + "/skus", 200, headers, {"skus": [new_sku]})
    request(base, "PUT", goods + "/skus/prices", 200, headers, {"prices": {"tea-a": 1500}})
    payment = {"paidAmountCent": 2500}
    request(base, "POST", order + "/payment", 400, headers, payment)
    key = {"Idempotency-Key": "runner-a1"}
    paid = request(base, "POST", order + "/payment", 200, {**headers, **key}, payment)
    replay = request(base, "POST", order + "/payment", 200, {**headers, **key}, payment)
    require(paid["paidTime"] and replay["paidTime"] == paid["paidTime"], "payment replay diverged")
    if host == "cqrs":
        request(base, "GET", order, 404, headers)
        history = request(base, "GET", order + "/history", 200, headers)
        require([item["orderState"] for item in history] == ["AWAITING_PAYMENT", "CONFIRMED"],
                "incorrect order history")
        request(base, "POST", prefix + "/projections/orders/A1", 200, headers)
    saved = request(base, "GET", order, 200, headers)
    require(saved["orderState"] == "CONFIRMED" and saved["items"][0]["unitPriceCent"] == 1250,
            "unexpected committed order snapshot")
    request(base, "POST", order + "/fulfill", 200, headers)
    receipt = request(base, "POST", order + "/payment", 200, {**headers, **key}, payment)
    require(receipt == paid, "payment replay did not return the original receipt")
    request(base, "POST", order + "/payment", 409, {**headers, "Idempotency-Key": "changed"}, payment)
    if host == "cqrs":
        history = request(base, "GET", order + "/history", 200, headers)
        require(len(history) == 3, "payment replay appended another event")
        request(base, "POST", prefix + "/projections/orders/A1", 200, headers)
    current = request(base, "GET", order, 200, headers)
    require(current["fulfillmentState"] == "FULFILLED", "payment replay changed fulfillment")
    request(base, "POST", order + "/cancel", 409, headers)
    if session:
        request(base, "POST", "/auth/logout", 204, headers)
        request(base, "GET", order, 401, headers)


def verify_store_libraries(jar, store):
    libs = [path.name for path in (jar.parent / "lib").rglob("*.jar")]
    prefix = "io.ddd4j.quarkus.ddd4j-quarkus-sample-infrastructure-"
    adapters = [name[len(prefix):].split("-")[0] for name in libs if name.startswith(prefix)]
    require(sorted(adapters) == sorted(["common", store]), f"{store} unexpected adapters {adapters}")
    for name in libs:
        require("ddd4j-sample-" not in name and "sample-testkit" not in name
                and "testcontainers" not in name, f"{store} unexpected library {name}")
    if store == "r2dbc":
        require(any("io.asyncer.r2dbc-mysql-" in name for name in libs), "missing R2DBC MySQL driver")
        require(not any("mysql-connector-j" in name for name in libs), "JDBC found in R2DBC application")
        for arch in ("osx-aarch_64", "osx-x86_64"):
            require(any(name.startswith("io.netty.netty-resolver-dns-native-macos-")
                        and name.endswith(f"-{arch}.jar") for name in libs),
                    f"missing Netty macOS DNS library for {arch}")


def run(host, credentials="distinct"):
    jar = runner(host)
    verify_store_libraries(jar, host if host in MYSQL_HOSTS else "panache")
    if host in MYSQL_HOSTS:
        with mysql() as db:
            serve(host, jar, credentials, db)
            serve(host, jar, credentials, db, restarted=True)
    else:
        serve(host, jar, credentials, {})


def serve(host, jar, credentials, db, restarted=False):
    writer, reader = secrets.token_urlsafe(), secrets.token_urlsafe()
    env = isolated_env()
    env.update(db)
    if credentials != "missing":
        env.update(TRADE_ALICE_KEY=writer, TRADE_BOB_KEY=writer if credentials == "shared" else reader)
    with tempfile.TemporaryDirectory(prefix="ddd4j-trade-") as folder:
        log = Path(folder) / "server.log"
        with log.open("wb") as output:
            proc = subprocess.Popen([java(), "-Dquarkus.http.host=127.0.0.1", "-Dquarkus.http.port=0",
                                     "-jar", str(jar)], cwd=folder, env=env,
                                    stdout=output, stderr=subprocess.STDOUT)
            try:
                deadline = time.monotonic() + 100
                while time.monotonic() < deadline and proc.poll() is None:
                    match = re.search(r"Listening on:\s+(http://127\.0\.0\.1:\d+)", log.read_text(errors="replace"))
                    if match:
                        if restarted:
                            base = match.group(1)
                            saved = request(base, "GET", "/api/orders/A1", 200, {"X-Tenant-Id": "east"})
                            require(saved["fulfillmentState"] == "FULFILLED" and saved["paidAmountCent"] == 2500
                                    and saved["items"][0]["unitPriceCent"] == 1250, "restart lost trade data")
                            request(base, "GET", "/api/orders/A1", 404, {"X-Tenant-Id": "west"})
                            print(f"{host} restart checks passed", flush=True)
                        elif credentials == "distinct":
                            check(match.group(1), host, writer, reader)
                            print(f"{host} HTTP checks passed", flush=True)
                        else:
                            for user in ("alice", "bob"):
                                request(match.group(1), "POST", "/auth/login", 401, {},
                                        {"username": user, "password": writer})
                            print(f"{host} rejected {credentials} credentials", flush=True)
                        if host == "r2dbc":
                            require("Unable to load io.netty.resolver.dns.macos.MacOSDnsServerAddressStreamProvider"
                                    not in log.read_text(errors="replace"), "R2DBC fell back to system DNS")
                        return
                    time.sleep(0.2)
                raise RuntimeError(f"{host} failed to start, exit={proc.poll()}")
            finally:
                if proc.poll() is None:
                    proc.terminate()
                    try:
                        proc.wait(timeout=15)
                    except subprocess.TimeoutExpired:
                        proc.kill()
                        proc.wait()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--host", choices=HOSTS, help="只验证指定的宿主，默认验证全部")
    selected = parser.parse_args().host
    for module in (selected,) if selected else HOSTS:
        run(module)
        if module in SESSION_HEADERS:
            run(module, "missing")
            run(module, "shared")
