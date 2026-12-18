#!/usr/bin/env python3
"""启动分层订单或消息应用。临时 Broker 只向本机回环地址开放。"""

import argparse
from contextlib import contextmanager, nullcontext
import os
import secrets
import signal
import socket
import subprocess
import time

from trade_mysql import isolated_env, java, runner

HOSTS = ("layered", "layered-panache", "mq-disruptor", "mq-kafka", "mq-rabbitmq")
BROKERS = ("mq-kafka", "mq-rabbitmq")


def docker(*args, **kwargs):
    return subprocess.check_output(["docker", *args], text=True, **kwargs).strip()


@contextmanager
def broker(host):
    """KRaft 对外广播的地址必须与宿主实际端口一致。"""
    if host == "mq-kafka":
        with socket.socket() as sock:
            sock.bind(("127.0.0.1", 0))
            port = sock.getsockname()[1]
        endpoint = f"127.0.0.1:{port}"
        config = {
            "CLUSTER_ID": secrets.token_urlsafe(16),
            "KAFKA_NODE_ID": "1",
            "KAFKA_PROCESS_ROLES": "broker,controller",
            "KAFKA_CONTROLLER_QUORUM_VOTERS": "1@localhost:9093",
            "KAFKA_CONTROLLER_LISTENER_NAMES": "CONTROLLER",
            "KAFKA_INTER_BROKER_LISTENER_NAME": "INTERNAL",
            "KAFKA_LISTENER_SECURITY_PROTOCOL_MAP": "INTERNAL:PLAINTEXT,CONTROLLER:PLAINTEXT,EXTERNAL:PLAINTEXT",
            "KAFKA_LISTENERS": "INTERNAL://:9092,CONTROLLER://:9093,EXTERNAL://:9094",
            "KAFKA_ADVERTISED_LISTENERS": f"INTERNAL://localhost:9092,EXTERNAL://{endpoint}",
            "KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR": "1",
            "KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR": "1",
            "KAFKA_TRANSACTION_STATE_LOG_MIN_ISR": "1",
            "KAFKA_GROUP_INITIAL_REBALANCE_DELAY_MS": "0",
        }
        image, binding = "confluentinc/cp-kafka:7.7.2", endpoint + ":9094"
        check = ["kafka-topics", "--bootstrap-server", "localhost:9092", "--list"]
        settings = {"DDD4J_MQ_KAFKA_BOOTSTRAP_SERVERS": endpoint}
    elif host == "mq-rabbitmq":
        config = {"RABBITMQ_DEFAULT_USER": "sample", "RABBITMQ_DEFAULT_PASS": secrets.token_hex(24)}
        image, binding = "rabbitmq:3.13-management-alpine", "127.0.0.1::5672"
        settings = {"DDD4J_MQ_RABBIT_USERNAME": config["RABBITMQ_DEFAULT_USER"],
                    "DDD4J_MQ_RABBIT_PASSWORD": config["RABBITMQ_DEFAULT_PASS"],
                    "DDD4J_MQ_RABBIT_HOST": "127.0.0.1"}
    else:
        raise ValueError(host)
    flags = [value for key in config for value in ("--env", key)]
    container = docker("run", "--detach", "--rm", "--publish", binding, *flags, image,
                       env={**os.environ, **config})
    try:
        if host == "mq-rabbitmq":
            settings["DDD4J_MQ_RABBIT_PORT"] = docker("port", container, "5672/tcp").rsplit(":", 1)[1]
        deadline = time.monotonic() + 120
        while time.monotonic() < deadline:
            if not docker("ps", "--quiet", "--filter", "id=" + container):
                raise RuntimeError(f"{host} 容器已退出")
            try:
                if host == "mq-kafka":
                    docker("exec", container, *check, timeout=12, stderr=subprocess.DEVNULL)
                else:
                    # 用宿主端口验证 AMQP 握手，不在初始化过程中启动第二个 Erlang 节点。
                    with socket.create_connection(("127.0.0.1", int(settings["DDD4J_MQ_RABBIT_PORT"])), 2) as conn:
                        conn.sendall(b"AMQP\x00\x00\x09\x01")
                        if conn.recv(1) != b"\x01":
                            raise ConnectionError("AMQP 未就绪")
            except (OSError, subprocess.CalledProcessError, subprocess.TimeoutExpired):
                time.sleep(1)
                continue
            yield settings
            return
        raise TimeoutError(f"{host} 未就绪")
    finally:
        if docker("ps", "--quiet", "--filter", "id=" + container):
            subprocess.run(["docker", "stop", "--time", "10", container], check=True, stdout=subprocess.DEVNULL)


@contextmanager
def application(host, *, temporary=False, verify=False, output=None, cwd=None):
    module = "layered" if host == "layered-panache" else host
    jar = runner(module)
    env = isolated_env()
    if temporary or verify:
        env = {k: v for k, v in env.items() if not k.startswith("DDD4J_MQ_") and not (verify and k.startswith("QUARKUS_HTTP_"))}
    with broker(host) if temporary else nullcontext({}) as settings:
        options = ["-Dquarkus.http.host=127.0.0.1"]
        if verify:
            options.append("-Dquarkus.http.port=0")
        if host == "layered-panache":
            options.append("-Dquarkus.profile=panache")
        process = subprocess.Popen([java(), *options, "-jar", str(jar)], env={**env, **settings}, cwd=cwd,
                                   stdout=output, stderr=subprocess.STDOUT)
        try:
            yield process
        finally:
            if process.poll() is None:
                process.terminate()
                try:
                    process.wait(timeout=20)
                except subprocess.TimeoutExpired:
                    process.kill()
                    process.wait()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("host", choices=HOSTS)
    parser.add_argument("--temporary-broker", action="store_true", help="启动并在退出时关闭独立 Docker Broker")
    args = parser.parse_args()
    if args.temporary_broker and args.host not in BROKERS:
        parser.error("临时 Broker 仅适用于 mq-kafka 和 mq-rabbitmq")
    signal.signal(signal.SIGTERM, signal.default_int_handler)
    try:
        with application(args.host, temporary=args.temporary_broker) as process:
            return process.wait()
    except KeyboardInterrupt:
        return 130


if __name__ == "__main__":
    raise SystemExit(main())
