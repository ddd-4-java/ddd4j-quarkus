#!/usr/bin/env python3
"""校验打包后的两种分层订单模式和三个真实消费者。"""
import argparse
import json
from pathlib import Path
import re
import tempfile
import time
from urllib.error import HTTPError
from urllib.request import ProxyHandler, Request, build_opener
from uuid import uuid4

from order_apps import BROKERS, HOSTS, application

HTTP = build_opener(ProxyHandler({}))


def require(ok, message):
    if not ok:
        raise RuntimeError(message)


def check(host, base):
    def request(path, body=None, expected=(200,)):
        data = json.dumps(body).encode() if body is not None else None
        try:
            result = HTTP.open(Request(base + path, data, {"Content-Type": "application/json"}), timeout=15)
        except HTTPError as exc:
            result = exc
        with result:
            require(result.status in expected, f"{host} {path} HTTP {result.status}, expected {expected}")
            if result.status == 200:
                return json.load(result)

    order = {"orderNo": "O-" + uuid4().hex, "buyerId": "customer-17", "buyerName": "示例买家"}
    if host.startswith("layered"):
        require(request("/hello")["data"] == "ddd4j-quarkus", "hello")
        saved = request("/api/orders", order)["data"]
        path = f"/api/orders/{saved['id']}"
        require(saved["status"] == "CREATED" and request(path)["data"]["orderNo"] == order["orderNo"], "create")
        for action, status in (("pay", "PAID"), ("ship", "SHIPPED")):
            require(request(path + "/" + action, {})["data"]["status"] == status, action)
            require(request(path)["data"]["status"] == status, "read back " + action)
        request(path + "/cancel", {}, (409,))
        request("/api/orders/9999999", expected=(400,))
        return

    request("/orders/missing/projection", expected=(404,))
    request("/orders", {"buyerId": "invalid"}, (400,))
    saved = request("/orders", order)
    require(saved["id"] and saved["status"] == "CREATED" and saved["buyerId"] == order["buyerId"]
            and saved["orderNo"] == order["orderNo"] and saved["totalAmount"] == 0, "create")
    expected = {"orderId": saved["id"], "orderNo": order["orderNo"], "buyerName": order["buyerName"],
                "topic": "ORDER", "tag": "created" if host == "mq-rabbitmq" else "CREATED"}
    deadline = time.monotonic() + 30
    while time.monotonic() < deadline:
        projection = request(f"/orders/{saved['id']}/projection", expected=(200, 404))
        if projection is not None:
            require(projection == expected, "consumer payload mismatch")
            return
        time.sleep(0.2)
    raise TimeoutError(f"{host} 未收到订单投影")


def run(host):
    with tempfile.TemporaryDirectory(prefix="order-") as folder:
        log = Path(folder) / "app.log"
        with log.open("wb") as output, application(host, temporary=host in BROKERS, verify=True,
                                                    output=output, cwd=folder) as process:
            deadline = time.monotonic() + 100
            while process.poll() is None and time.monotonic() < deadline:
                text = log.read_text(errors="replace")
                address = re.search(r"Listening on: (http://127\.0\.0\.1:\d+)", text)
                if address:
                    if host == "layered-panache":
                        require("Profile panache activated" in text, "Panache profile not active")
                    check(host, address.group(1))
                    print(host, "HTTP checks passed", flush=True)
                    return
                time.sleep(0.25)
            raise RuntimeError(f"{host} 未能启动，退出码 {process.poll()}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--host", choices=HOSTS)
    selected = parser.parse_args().host
    for name in (selected,) if selected else HOSTS:
        run(name)
