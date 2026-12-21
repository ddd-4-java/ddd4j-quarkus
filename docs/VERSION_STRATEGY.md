# ddd4j-quarkus 版本线策略

> 本文档定义 ddd4j-quarkus 仓库的版本线命名规则、与 ddd4j 主仓的对齐矩阵、以及 quarkus-bom 版本对齐规则。

---

## 版本线命名规则

ddd4j-quarkus 采用 **语义化版本线 + 日期戳** 的命名规则：

```
{major}.{minor}.x.{yyyymmdd}-SNAPSHOT
```

- `{major}.{minor}`：DDD4J Quarkus 维护线版本，两条线共用修复后的 Quarkus 平台
- `{yyyymmdd}`：版本线冻结日期（如 20260730 表示 2026-07-30 冻结）
- `-SNAPSHOT`：快照版本标识

---

## 与 ddd4j 主仓的版本对齐矩阵

| ddd4j-quarkus 版本线                        | revision                | quarkus-bom | ddd4j 主仓分支 | ddd4j 主仓 revision     | Java |
|---------------------------------------------|-------------------------|-------------|----------------|-------------------------|------|
| feature/3.3.x（对应 ddd4j 2.0.x）           | 3.3.x.20260630-SNAPSHOT | 3.40.2.1      | feature/2.0.x  | 2.0.x.20260630-SNAPSHOT | 17   |
| master、feature/4.0.x（对应 ddd4j 3.0.x） | 4.0.x.20260630-SNAPSHOT | 3.40.2.1      | feature/3.0.x  | 3.0.x.20260630-SNAPSHOT | 21   |

**注意**：master 与 feature/4.0.x 同属 4.0.x 版本线，revision 为 4.0.x.20260630-SNAPSHOT，依赖的 ddd4j 主仓底座为
feature/3.0.x 的 3.0.x.20260630-SNAPSHOT。

---

## quarkus-bom 版本对齐规则

| Quarkus 主线 | quarkus-bom | Hibernate ORM | Agroal | Jackson |
|--------------|-------------|---------------|--------|---------|
| 3.40.x       | 3.40.2.1    | 7.4.17.Final  | 3.2.1  | 2.21.8  |

**关键约束**：

- 两条线均遵循平台 Jackson 2.21.8 和 annotations 2.21。4.0.x 底座另用 tools.jackson 3.1.10，与该注解版本兼容。

- 运行时和构建测试依赖均要求 `com.mysql:mysql-connector-j:26.10.0`。[BOM 校验](../ddd4j-quarkus-dependencies/src/test/python/verify_bom_arbitration.py)分别对照 Quarkus 3 平台和本仓的有效构建模型。[安全扫描](superpowers/specs/2026-12-17-security-gate.md)对照两份 SBOM 核验最终驱动。

## 分支管理

| 分支 | 用途 | 构建方式 |
| --- | --- | --- |
| `feature/3.3.x` | DDD4J 2.0.x 维护线 | JDK 17 编译，JDK 17 和 21 验证，`./mvnw` 使用 Maven 3.9.16 |
| `feature/4.0.x` | DDD4J 3.0.x 维护线 | JDK 21，`./mvnw-quarkus` 使用 Maven 4.0.0-rc-6 |
| `master` | 默认分支，调度维护线安全扫描和每周依赖维护 | JDK 21，`./mvnw-quarkus`，从固定的公共源码构建快照依赖 |

## Maven 聚合方式

两条维护线都使用 `<modules>`。4.0.x 的[根 POM](../pom.xml)采用 Model 4.1.0，保留 Quarkus 引导解析器可读取的聚合声明。3.3.x 采用 Model 4.0.0。

```xml
<modules>
    <module>ddd4j-quarkus-data-event-store-panache</module>
</modules>
```

涉及 Maven 模型或 Quarkus 平台的升级，需验证完整工作区中的 `@QuarkusTest`、独立消费和[启动日志](https://github.com/ddd-4-java/ddd4j-quarkus/blob/feature/4.0.x/docs/MAVEN4-QUARKUS-SETTINGS-WORKAROUND.md)。

## GitHub Actions 配置

[主工作流](../.github/workflows/ci.yml)为每项 Maven 任务创建独立空仓库。公开 PR 通过[源码脚本](../scripts/install-public-snapshots.sh)按固定提交安装上游依赖。受保护维护线推送或手动运行时使用只读 `MAVEN_SETTINGS_XML`，验证独立消费后再执行全仓构建、认证和消息测试。

[依赖维护](weekly-dependencies.md)按目标分支策略更新候选版本。[完整安全扫描](superpowers/specs/2026-12-17-security-gate.md)另行核对两条维护线的构件与报告。

## 参考

- [Quarkus 版本线](https://quarkus.io/blog/)
- [ddd4j 主仓](https://github.com/ddd-4-java/ddd4j)
- [Testcontainers 模块](https://testcontainers.com/modules/)
