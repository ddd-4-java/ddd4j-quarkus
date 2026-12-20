#!/usr/bin/env python3
"""用一次性 MySQL 启动一个已打包的 Quarkus 商品交易示例。"""

import argparse
import os
import secrets
import subprocess
import tempfile
import time
from contextlib import contextmanager
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
STORES = ("jpa", "mybatis", "mybatisplus", "r2dbc")


def runner(host):
    jar = ROOT / ("ddd4j-quarkus-sample-" + host) / "target/quarkus-app/quarkus-run.jar"
    if not jar.is_file():
        raise FileNotFoundError(f"请先构建 {jar.parents[2].name}，缺少 {jar}")
    return jar


def java():
    return str(Path(os.environ["JAVA_HOME"]) / "bin/java") if os.environ.get("JAVA_HOME") else "java"


def isolated_env():
    return {key: value for key, value in os.environ.items() if not key.startswith(
        ("TRADE_", "QUARKUS_DATASOURCE_", "QUARKUS_HIBERNATE_ORM_", "QUARKUS_PROFILE", "QUARKUS_CONFIG_"))}


@contextmanager
def mysql():
    """仅向回环地址发布随机端口，不挂载宿主数据目录，容器随本次运行释放。"""
    user = "trade"
    password = secrets.token_urlsafe(32)
    env = dict(os.environ, MYSQL_DATABASE="ddd4j_trade", MYSQL_USER=user,
               MYSQL_PASSWORD=password, MYSQL_ROOT_PASSWORD=secrets.token_urlsafe(32))
    container = subprocess.check_output([
        "docker", "run", "--detach", "--rm", "--publish", "127.0.0.1::3306",
        "--tmpfs", "/var/lib/mysql:rw,size=768m", "--tmpfs", "/var/run/mysqld:rw,size=16m",
        "--tmpfs", "/tmp:rw,size=64m", "--env", "MYSQL_DATABASE", "--env", "MYSQL_USER",
        "--env", "MYSQL_PASSWORD", "--env", "MYSQL_ROOT_PASSWORD", "mysql:8.0.36"
    ], env=env, text=True).strip()
    try:
        deadline = time.monotonic() + 100
        while time.monotonic() < deadline:
            # 等待业务用户能够通过 TCP 读库，避免把初始化阶段的临时服务误判为就绪。
            ready = subprocess.run([
                "docker", "exec", "--env", "MYSQL_PWD", container, "mysql", "--protocol=tcp",
                "--connect-timeout=2", "-h127.0.0.1", "-u", user, "ddd4j_trade", "-e", "SELECT 1"
            ], env=dict(os.environ, MYSQL_PWD=password), stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
            if ready.returncode == 0:
                binding = subprocess.check_output(["docker", "port", container, "3306/tcp"], text=True).strip()
                host, port = binding.rsplit(":", 1)
                if host != "127.0.0.1" or not port.isdecimal():
                    raise RuntimeError("MySQL 端口未绑定到本机回环地址")
                yield {"TRADE_DB_HOST": host, "TRADE_DB_PORT": port,
                       "TRADE_DB_USER": user, "TRADE_DB_PASSWORD": password}
                return
            if subprocess.run(["docker", "inspect", "--format", "{{.State.Running}}", container],
                              capture_output=True, text=True).stdout.strip() != "true":
                raise RuntimeError("MySQL 已退出，请检查 Docker 可用空间和内存")
            time.sleep(1)
        raise TimeoutError("MySQL 未就绪")
    finally:
        subprocess.run(["docker", "stop", container], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("store", choices=STORES)
    args = parser.parse_args()
    jar = runner(args.store)
    with mysql() as db, tempfile.TemporaryDirectory(prefix="ddd4j-") as cwd:
        env = isolated_env()
        env.update(db)
        with subprocess.Popen([java(), "-Dquarkus.http.host=127.0.0.1", "-jar", str(jar)],
                              env=env, cwd=cwd) as app:
            try:
                return app.wait()
            except KeyboardInterrupt:
                app.terminate()
                return 130


if __name__ == "__main__":
    raise SystemExit(main())
