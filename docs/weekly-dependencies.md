# 每周全分支依赖维护统一契约

本契约自 2026-10-14 起适用。Quarkus 仓库的[维护工作流](../.github/workflows/weekly-dependencies.yml)通过[依赖检查脚本](../scripts/dependencies/check_dependencies.py)读取各分支的[版本策略](../.github/dependency-policy.json)。

## 行为与验收

- .github 中的维护任务沿用 DDD4J 系列仓库的 `.github/workflows/weekly-dependencies.yml`、`scripts/dependencies/check_dependencies.py` 和控制器测试。Quarkus 额外使用 `scripts/dependencies/weekly_quarkus.py` 验证平台、测试与扫描证据。每个本地和 GitHub 分支保留这套文件。
- 每周一北京时间 10:17（UTC 02:17）调度。GitHub schedule 仅在默认分支触发；控制器分页枚举全部分支及 SHA，按不可变 SHA 检出。feature、fix、opt、agent、backup 全部纳入；仅排除本 CI 生成的 `automation/dependencies/`，避免递归。超过 256 分支显式失败，不截断。
- 使用被检查分支的策略文件；分支可独立调整。`branches` 使用 glob，按配置顺序合并，后面的固定版本覆盖前面的固定版本，排除列表累加。
- 固定版本优先于排除：`fixed_properties` 或 `fixed_dependencies` 强制指定版本，允许降级；`exclude` 和 `exclude_properties` 保留版本；其余源码控制的依赖、BOM、外部父版本只选择当前主次版本内可取得的稳定补丁。项目版本、Java/Maven 工具链及 reactor 版本保持原契约。不在 POM 使用 LATEST。
- Versions Maven Plugin 2.23.0 更新属性和依赖字面量。外部父 POM 中本项目显式引用的版本属性，从 effective POM 解析后在根 POM 覆盖；排除项及共享属性受保护。BOM 隐式管理及传递依赖通过 BOM 升级取得版本，不改写上游 BOM。非属性形式的构建插件升级不在本次依赖更新范围。
- 先构建/测试并扫描当前依赖，再在临时检出中更新、构建/测试并扫描候选。固定项和排除项仍参与直接、传递、test、provided 漏洞扫描。扫描使用 Java 21，构建沿用分支 JDK 和 Wrapper；无 Wrapper 使用经 SHA-512 校验的 Maven 3.9.16 / 4.0.0-rc-7。
- CVSS >= 7、构建/测试失败、策略未生效、解析或扫描失败、报告丢失或为空均失败。即使候选通过，原依赖漏洞仍保留失败状态。保留 Enforcer 和独立的安全、发布门禁。
- 无根 POM 分支记录 `not-applicable-no-maven-project`，不宣称完成 Maven 扫描。每分支保留 SHA、阶段状态、策略和扫描报告 30 天。可提案的 POM 补丁单独保留 1 天。
- 修改维护工作流、依赖策略或 `scripts/dependencies/` 的 push 和 PR 仅触发无凭据的控制器测试与策略校验。受保护的 `master` 上的定时或手动运行检查全部目标分支。手动 `dry_run` 默认 true，仍更新临时 POM、构建和扫描，但不创建 PR。定时运行或手动选择 `dry_run=false` 时，仅为受保护维护线上通过检查且有实际 POM 改动的候选提出升级 PR，保留人工合并。合并后源码依赖才真正更新。

## 三条受保护分支的验收

在 master 的 Weekly dependency maintenance 手动选择 dry_run=true。每个目标按固定提交检出，使用独立空 Maven 仓库。演练执行全部升级命令和候选检查，不上传候选补丁，不创建分支或 PR。

平台的直接管理项优先于导入 BOM。策略保护与官方平台重叠的版本属性和 JAXB、Hibernate、Reactor 的字面量，避免单独升级破坏仲裁。它们仍参加两轮安全扫描。独立的 Hutool、Dubbo、RocketMQ 和 Quarkiverse 扩展仍按策略升级。更新 Quarkus 时需同步复核这些约束。

1. 对基线执行两次 BOM 仲裁，分别核对官方平台和 Connector/J 26.10.0 覆盖后的全部叶子模块。使用分支 JDK 执行全仓 clean install，核对 CI 要求的具名测试、零跳过、Quarkus 日志和打包产物。
2. 生成运行时与构建测试两份 CycloneDX 清单，逐件校验 JAR 哈希。用 Java 21 和当轮更新的数据库执行 Dependency-Check 13，复用 Security gate 的产品身份复核、CVSS 门槛与扫描覆盖校验。
3. 按策略执行依赖升级，复核候选生效模型和实际依赖树。对候选重新执行以上两步。无可用更新也要完成两轮验证。任一阶段失败或缺失都会阻断周检。
4. 下载对应 SHA 的 dependencies 报告。核对数据库摘要、实际坐标变化（changes.json）、固定版本（candidate-pins.json）和 result.json 的各阶段结果。baseline 与 updated 分别保存 BOM 和测试计数以及七份通过校验的安全报告。用 security-manifest.json 核对提交、运行号、尝试次数与每份报告的 SHA-256。独立的 Security gate 仍按原触发条件运行。

### 核对 JNA 的产品身份

Dependency-Check 13 可能把 Java Native Access 的 5.x 版本识别为 Sun Java SE 运行时。针对 jna 5.8.0 和 jna-jpms 5.19.1，先核对 SBOM 坐标、JAR 文件名和 SHA-256，再检查原始报告中实际命中的产品及已复核的 Java SE 公告。只有全部匹配才校正该 JAR 的 Sun Java SE 产品标识。新公告、不同制品或混合产品匹配必须重新复核。保留原始扫描、二次扫描、最终报告差异校验和 JAR 覆盖检查。

## 配置示例

```json
{
  "exclude": ["io.ddd4j*:*"],
  "exclude_properties": ["ddd4j*.version"],
  "fixed_properties": {"guava.version": "33.4.8-jre"},
  "fixed_dependencies": {"commons-io:commons-io": "2.19.0"},
  "cvss_threshold": 7,
  "branches": {
    "feature/legacy*": {"fixed_properties": {"guava.version": "31.1-jre"}}
  }
}
```

固定属性/坐标必须存在并最终生效，否则失败。共享属性冲突不能绕过排除：应统一固定相关属性或调整明确策略。示例只演示格式，不是项目推荐版本。

## 现有兼容策略

- ddd4j：沿用原先排除的 Spring、Jackson 2/3、内部 ddd4j 和 Easy4J；有 Disruptor 的分支按 JDK 8 固定 3.4.4、JDK 17/21 固定 4.0.0。
- Boot：沿用原先排除的 Spring、Jackson 2/3 和内部 ddd4j。
- Javalin：沿用原先排除的 Javalin/OpenAPI 和内部 ddd4j。
- Quarkus 的 `master` 跟随 `feature/4.0.x`。`master`、`feature/3.3.x` 和 `feature/4.0.x` 都固定 `quarkus-bom.version=3.40.2.1` 和 `mysql.version=26.10.0`。`feature/3.3.x` 使用 JDK 17 和 `./mvnw`，另外两条分支使用 JDK 21 和 `./mvnw-quarkus`。保留策略中五个 EasyExcel 坐标的 5.0.1 版本，排除内部 DDD4J。Quarkiverse 扩展采用独立版本。
- Cloud：沿用原先排除的 Spring、Alibaba Cloud、内部 ddd4j 和对应版本属性。

固定版本和排除项仍参加漏洞扫描。调整 Quarkus 或 Connector/J 时须同时核对[平台 BOM 与构建模型](../ddd4j-quarkus-dependencies/src/test/python/verify_bom_arbitration.py)，并按[安全门禁](superpowers/specs/2026-12-17-security-gate.md)核实两份 SBOM 中的实际驱动。项目继续使用 Quarkus 3。

## 凭据与运行

仅受保护的 master 调度。所有分支按发现的提交执行检查，仅受保护的 `feature/3.3.x`、`feature/4.0.x` 及提交与调度 SHA 一致的受保护 `master` 可使用只读 Maven 配置和本轮扫描库。若发现 master 已移动或保护缺失，调度失败，需从新提交重新运行。自动提案和候选补丁上传始终仅限两条受保护维护线，`master` 只做验证。独立的提案任务复核分支和 SHA，仅允许修改已有普通 POM 文件，不执行项目命令。报告不包含设置、原始日志或有效 POM。

- `MAVEN_SETTINGS_XML` 兼容原文 XML 和 base64 XML。私有仓库需相应认证；不将凭据写入 artifact。
- 只有未检出源码的独立更新任务使用组织密钥 `NVD_API_KEY`，通过环境变量向 Dependency-Check 13.0.0 提供。每次调度强制刷新一次数据，仅在成功后共享给三条受保护分支。两轮扫描使用相同来源的数据库。密钥缺失、更新失败、缓存未精确命中或校验失败均阻断检查。其他分支仅使用公开数据源，不注入凭据。独立的 [Security gate](superpowers/specs/2026-12-17-security-gate.md) 仍在原受保护环境运行。
- 可选 `DEPENDENCY_UPDATE_TOKEN` 或现有 `RENOVATE_TOKEN`，用于使升级 PR 触发已有 CI。没有时使用 GITHUB_TOKEN，需仓库允许 Actions 创建 PR；其提交不触发普通 push/PR 工作流，本工作流已验证候选。

```mermaid
flowchart TD
  A[默认分支每周或手动运行] --> B[分页列出全部分支和 SHA]
  B --> N[核对受保护分支及调度 SHA]
  N --> O[独立更新 NVD 数据库]
  O --> C[检出分支与分支策略]
  C --> D[原依赖构建测试与漏洞扫描]
  C --> E{更新策略}
  E --> F[固定指定版本]
  E --> G[排除项保持]
  E --> H[其余最新稳定版本]
  F --> I[验证策略实际生效]
  G --> I
  H --> I
  I --> J[候选构建测试与漏洞扫描]
  J -->|受保护维护线通过且有改动、非 dry_run| K[提出升级 PR]
  D --> L[保存各阶段结果]
  J --> L
  I -->|失败| L
  K --> M[人工审核与合并]
```

## 验证边界

在仓库根目录执行 `python3 -B -m unittest discover -s scripts/dependencies/tests -v` 和 `actionlint .github/workflows/weekly-dependencies.yml`。检查完整运行时按分支 SHA 下载报告，核对 `branch.json`、`result.json`、基线和候选扫描结果。候选通过时，原依赖的失败仍应可见。

控制器单测、actionlint、全分支 POM/策略/工具链检查和真实 Maven 微型项目更新，与各分支完整构建和 NVD 扫描是不同证据。本地检查不证明全部分支无漏洞；完整运行需检查各分支扫描及构建报告。

两条维护线还固定 MyBatis-Plus 3.5.18.1 与 Jedis 7.5.3。升级前同时更新依赖策略、有效模型断言和运行包检查，操作步骤见[兼容指南](MAINTENANCE-PARITY.md)。
