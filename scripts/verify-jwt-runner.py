"""Exercise both modes of the packaged app without printing credentials."""
import os
from pathlib import Path
import secrets
import socket
import subprocess
import time
import urllib.error
import urllib.parse
import urllib.request
import zipfile

samples = Path(__file__).resolve().parents[1] / "ddd4j-quarkus-samples"
runner = samples / "ddd4j-quarkus-sample-jwt/target/quarkus-app/quarkus-run.jar"


def clean_classpath():
    jars = list(samples.glob("*/target/**/*.jar"))
    if not jars:
        raise RuntimeError("No packaged samples")
    for jar in jars:
        with zipfile.ZipFile(jar) as archive:
            for path in archive.namelist():
                if ("org/springframework/" in path or "io/quarkus/spring/" in path
                        or "META-INF/maven/org.springframework" in path):
                    raise RuntimeError(f"Unexpected Spring content in {jar}: {path}")


def verify(trade):
    env = dict(os.environ, DEMO_TRADE=str(trade).lower())
    for account in ("alice", "bob", "carol", "mallory"):
        env["DEMO_PASSWORD_" + account.upper()] = secrets.token_hex(24)
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        port = sock.getsockname()[1]

    def call(path, status, token=None, user=None):
        body = None if path == "me" else b""
        if user:
            body = urllib.parse.urlencode(dict(user=user, password=env["DEMO_PASSWORD_" + user.upper()])).encode()
        headers = {"Authorization": "Bearer " + token} if token else {}
        req = urllib.request.Request(f"http://127.0.0.1:{port}/{path}", body, headers)
        try:
            response = urllib.request.urlopen(req, timeout=5)
        except urllib.error.HTTPError as error:
            response = error
        with response:
            if response.code != status:
                raise RuntimeError(f"{path} returned {response.code}, expected {status}")
            return response.read().decode()

    process = subprocess.Popen(["java", f"-Dquarkus.http.port={port}", "-jar", str(runner)], env=env)
    try:
        for _ in range(300):
            if process.poll() is not None:
                raise RuntimeError("JWT runner terminated")
            try:
                call("me", 401)
                break
            except urllib.error.URLError:
                time.sleep(0.2)
        else:
            raise RuntimeError("JWT runner startup timeout")
        buyer = call("login", 200, user="alice")
        if call("me", 200, buyer) != "alice":
            raise RuntimeError("Incorrect principal")
        if trade:
            order = "orders/" + call("orders", 200, buyer)
            call(order + "/pay", 403, call("login", 200, user="carol"))
            call(order + "/pay", 404, call("login", 200, user="mallory"))
            call(order + "/ship", 403, buyer)
            if call(order + "/pay", 200, buyer) != "PAID":
                raise RuntimeError("Payment failed")
            if call(order + "/ship", 200, call("login", 200, user="bob")) != "SHIPPED":
                raise RuntimeError("Shipping failed")
        else:
            call("orders", 404, buyer)
        call("logout", 204, buyer)
        call("me", 401, buyer)
        print("JWT packaged runner passed, trade =", trade)
    finally:
        process.terminate()
        try:
            process.wait(timeout=15)
        except subprocess.TimeoutExpired:
            process.kill()
            process.wait()


if __name__ == "__main__":
    clean_classpath()
    verify(False)
    verify(True)
