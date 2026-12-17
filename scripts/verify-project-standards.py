#!/usr/bin/env python3
"""核对当前宿主的项目指南和实际执行的契约，独立检出即可运行。"""
import argparse
from pathlib import Path
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
STORE_TESTS = {"jpa": "Jpa", "mybatis": "Mybatis", "mybatisplus": "MybatisPlus", "r2dbc": "R2dbc"}
ORDER_HOSTS = ("layered", "mq-disruptor", "mq-kafka", "mq-rabbitmq")
SUITES = (
    ("ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered",
     "io.ddd4j.quarkus.sample.layered.LayeredOrderApplicationTest",
     ("shouldExposeHello", "shouldRunCompleteOrderLifecycleAcrossAllStates")),
    ("ddd4j-quarkus-samples/ddd4j-quarkus-sample-layered",
     "io.ddd4j.quarkus.sample.layered.PanacheOrderTest",
     ("shouldCommitAndRollbackWithPanache",)),
    *(("ddd4j-quarkus-samples/ddd4j-quarkus-sample-mq-" + broker,
       f"io.ddd4j.sample.quarkus.mq.{broker}.SampleMq{prefix}BootTest",
       ("httpOrderReachesConsumerWithSamePayload",))
      for broker, prefix in (("disruptor", "Disruptor"), ("kafka", "Kafka"), ("rabbitmq", "Rabbit"))),
    ("ddd4j-quarkus-samples/ddd4j-quarkus-sample-domain",
     "io.ddd4j.quarkus.sample.domain.order.OrderDomainTest",
     ("payShouldTransitionToPaidAndRegisterEvent",
      "payShouldRejectNonCreatedOrder")),
    ("ddd4j-quarkus-samples/ddd4j-quarkus-sample-app",
     "io.ddd4j.quarkus.sample.app.order.service.OrderApplicationServiceTest",
     ("payOrderShouldTransitionStatusToPaid",
      "getOrderShouldThrowWhenOrderMissing")),
    ("ddd4j-quarkus-samples/ddd4j-quarkus-sample-bootstrap",
     "io.ddd4j.quarkus.sample.R2dbcTradeTest",
     ("cancellationRollsBackParentAndSkuAndKeepsQueryScope",
      "reactivePaymentSnapshotSurvivesCancellation")),
    ("ddd4j-quarkus-samples/ddd4j-quarkus-sample-panache",
     "io.ddd4j.quarkus.sample.panache.PanacheTradeTest",
     ("shouldPersistTheSameTradeAcrossTransactions",
      "shouldReplayFirstPaymentAfterFulfillmentAndRejectAnotherKey")),
    ("ddd4j-quarkus-samples/ddd4j-quarkus-sample-cqrs",
     "io.ddd4j.quarkus.sample.cqrs.OrderRollbackTest",
     ("shouldRollbackOrderHistoryAndOutboxWhenFinalStepFails",)),
    *(("ddd4j-quarkus-samples/ddd4j-quarkus-sample-infrastructure-" + adapter,
       f"io.ddd4j.quarkus.sample.infrastructure.{adapter}.TradePersistenceTest",
       ("shouldPersistTheSameTradeAcrossTransactions",))
      for adapter in ("jpa", "mybatis", "mybatisplus")),
    *(("ddd4j-quarkus-samples/ddd4j-quarkus-sample-" + store,
       f"io.ddd4j.quarkus.sample.{store}.{prefix}TradeTest",
       ("shouldCompleteTradeThroughMySqlHttpApi",))
      for store, prefix in STORE_TESTS.items()),
    *(("ddd4j-quarkus-samples/ddd4j-quarkus-sample-" + auth,
       f"io.ddd4j.quarkus.sample.{auth}.TradeAuthorizationTest",
       ("shouldEnforceTenantAndPermissionsAcrossAuthenticatedRequests",))
      for auth in ("satoken", "shiro")),
)


def verify_sample_modules():
    samples = ROOT / "ddd4j-quarkus-samples"
    modules = ET.parse(samples / "pom.xml").findall("{*}modules/{*}module")
    names = {module.text for module in modules}
    for suffix in ("client", "domain", "app", "bootstrap", "adapter-http",
                   "infrastructure-common", "infrastructure-jpa", "infrastructure-mybatis",
                   "infrastructure-mybatisplus", "infrastructure-panache", "infrastructure-r2dbc",
                   "panache", "auth-common", "testkit", "satoken", "shiro", "cqrs", *STORE_TESTS, *ORDER_HOSTS):
        name = "ddd4j-quarkus-sample-" + suffix
        if name not in names or ET.parse(samples / name / "pom.xml").findtext("{*}artifactId") != name:
            raise SystemExit(f"样例模块目录、制品和聚合声明不一致 {name}")
    for store in ("panache", *STORE_TESTS):
        name = "ddd4j-quarkus-sample-" + store
        pom = ET.parse(samples / name / "pom.xml")
        adapters = [dep.findtext("{*}artifactId", "") for dep in pom.findall("{*}dependencies/{*}dependency")
                    if dep.findtext("{*}scope", "compile") in ("compile", "runtime")
                    and dep.findtext("{*}artifactId", "").startswith("ddd4j-quarkus-sample-infrastructure-")]
        if adapters != ["ddd4j-quarkus-sample-infrastructure-" + store]:
            raise SystemExit(f"{name} 必须选用对应的独立仓储实现")
    for host in ("panache", *STORE_TESTS, "satoken", "shiro", "cqrs", *ORDER_HOSTS):
        name = "ddd4j-quarkus-sample-" + host
        pom = ET.parse(samples / name / "pom.xml")
        if pom.findtext("{*}properties/{*}quarkus.build.skip") != "false" or not any(
                plugin.findtext("{*}artifactId") == "quarkus-maven-plugin"
                and "build" in [goal.text for goal in plugin.findall(".//{*}goal")]
                for plugin in pom.findall("{*}build/{*}plugins/{*}plugin")):
            raise SystemExit(f"{name} 必须独立打包 Quarkus 应用")
    for name in names:
        pom = ET.parse(samples / name / "pom.xml")
        for dep in pom.findall("{*}dependencies/{*}dependency"):
            artifact = dep.findtext("{*}artifactId", "")
            if dep.findtext("{*}groupId") == "io.ddd4j" and artifact.startswith("ddd4j-sample-"):
                raise SystemExit(f"{name} 应使用本仓样例，发现外部样例依赖 {artifact}")


def verify(reports):
    verify_sample_modules()
    guide = (ROOT / "AGENTS.md").read_text(encoding="utf-8")
    properties = ET.parse(ROOT / "pom.xml").find("{*}properties")
    version = properties.findtext("{*}ddd4j.version", "")
    jdk = properties.findtext("{*}java.version")
    if not version.startswith("3.0.") or jdk != "21" or f"JDK {jdk}、DDD4J {version}" not in guide:
        raise SystemExit("请对照实际 POM 更新宿主与 DDD4J 维护线说明")
    for prefix, count in (("DDD4J-", 8), ("R", 10)):
        for index in range(1, count + 1):
            key = f"{prefix}{index:02d}"
            rows = [row for row in guide.splitlines() if row.startswith(f"| {key} |")]
            if len(rows) != 1 or not rows[0].split("|")[2].strip():
                raise SystemExit(f"AGENTS.md 缺少或重复标准 {key}")
    for link in re.findall(r"\]\(([^)]+\.java)\)", guide):
        if not (ROOT / link).is_file():
            raise SystemExit(f"样例源码已迁移，请更新指南 {link}")
    for module, name, methods in SUITES:
        source = ROOT / module / "src/test/java" / (name.replace(".", "/") + ".java")
        body = source.read_text(encoding="utf-8")
        for method in methods:
            if method not in guide or not re.search(rf"\bvoid\s+{method}\s*\(", body):
                raise SystemExit(f"缺少宿主契约或指南引用 {name}#{method}")
        if reports:
            required = [arg for method in methods for arg in ("--require-test", f"{name}#{method}")]
            subprocess.run([sys.executable, str(ROOT / "scripts/verify-test-reports.py"),
                            *required, str(ROOT / module)], check=True)
    print("已核对宿主指南、维护线和具名用例" + ("及其报告" if reports else "，未核验报告"))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--reports", action="store_true", help="额外检查本次构建的测试报告")
    verify(parser.parse_args().reports)
