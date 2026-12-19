# Security gate 验收约定

master 包含 4.0.x 代码，使用公共依赖执行 Java 构建。Security gate 只调度和核验两个受保护分支，不向调度任务提供扫描密钥。每周一 03:23 UTC 或手动运行 Security gate 时，按受保护的维护线分派，绑定并复核 HEAD、运行编号、结果和报告。两条线可并行，同一条线串行更新漏洞库，任一失败不取消另一条。维护线受保护的 push 也独立执行。

- 所有 PR 和普通推送执行只读 Security contract。特权扫描只允许本仓受保护的 feature/3.3.x 和 feature/4.0.x。禁止 pull_request_target、打印密钥、上传设置或 Maven 原始日志。
- NVD_API_KEY 仅由 ddd4j-security-scan 环境提供，环境限定上述两个分支。更新任务不检出仓库，只向更新步骤注入该变量。必须更新成功，缓存仅加速。缺密钥或缺库直接失败。
- 受保护项目构建只使用只读 MAVEN_SETTINGS_XML 和本次任务的空 Maven 仓库。3.3.x 使用 JDK 17 和 Maven 3，4.0.x 使用 JDK 21 和 mvnw-quarkus。使用真实构件生成运行时和含测试、provided、system 的两套 CycloneDX JSON/XML。
- Dependency-Check 包含测试及 provided 依赖，CVSS ≥ 7、分析错误、报告缺失、空依赖或 SARIF 发布失败均阻断。只上传校验过的七项报告与绑定提交的校验清单。漏洞导致的失败仍保留报告并尝试上传 SARIF。
- 单独的周依赖维护继续枚举全部分支，项目步骤不得接触 NVD 密钥或写令牌。项目外的发布任务仅接收受保护线的合格 POM 变更。
- 防删除、防强推和 Security contract 为三条线的必要保护，无绕过账号。独立审批待有第二名合资格审查者后启用。合同检查成功不能代替指定 SHA 的完整扫描。

## 完整性验收

两个 SBOM 中的每个 JAR 均从本次安装仓库按坐标、版本和 classifier 取出。存在 SBOM 哈希时必须匹配。每个 JAR 的 SHA-256 必须出现在扫描报告的主依赖或关联依赖中。纯 POM 只核对安装文件。缺项直接失败，即使 Maven 返回成功也不能放行。

Quarkus Hibernate Validator SPI 仅提供构建项。按已核查的 JAR 指纹移除错误关联的 Hibernate Validator 产品标识，保留 Quarkus 产品标识、验证器实现及全部 CVE。替换 JAR 后须重新核查。禁止按漏洞编号、严重性或整个依赖系列过滤。

## 扩展扫描的整改验收

- 两条维护线统一升级至 Quarkus 3.40.2.1 修复 Vert.x 风险，保留各自 JDK 和底座，所有叶子模块继续全量核验平台 BOM。4.0.x 按下述双重校验修复 Connector/J。
- 对真实受影响的库及内嵌实现进行替换或升级。保留容器和消息回归测试。仅对已证实产品误识别的具体版本按指纹与产品纠偏，保留真实产品、全部 CVE 和严重度门槛。

同一份漏洞库和输入执行三次 Dependency-Check。第一遍不加产品映射，只有明确的 CVSS 拦截才可进入复核。第二遍核对纠正后才出现的候选产品，仍然只允许明确的 CVSS 拦截进入复核。最终扫描必须完成原有的 CVSS ≥ 7 校验。每一遍都要求每个 JAR 的 SHA-256 在报告内。按原始报告的 SHA-256、文件名、错误产品和适用条件生成本次的 SHA-1 与 CPE 配对。复核后消失的每条结果都必须能在原始报告中解释，未知差异直接失败。新构件、新适用条件须重新核实，禁止直接复制旧指纹。

Testcontainers 2.0.5 固定调用 ZerodepDockerHttpClient。扩展模块 ddd4j-quarkus-extension-testcontainers 保留该二进制入口，交由非内嵌的 Docker Java HttpClient 5 传输处理。ddd4j-quarkus-mq-rocketmq 在自身 JAR 内提供独立命名空间的 Logback，ONS 只在测试时复用该实现，gRPC 传输使用平台 Netty。上游替换这些内嵌依赖后，应在验证 SBOM、真实容器通信和消息收发后移除兼容实现。

## 轻量认证回归

Shiro 轻量模式只允许 alice 和 bob。服务端按进程生成各自独立的临时凭据，登录和 Realm 使用同一来源。未知账号返回 403，响应不含内部凭据。保留轻量文本协议、Sa-Token 的上游身份契约、交易模式的真实口令校验及会话隔离和撤销测试。

## 4.0.x JDBC 驱动验收

1. 仅在生成基准有效模型时使用 3.40.2.1 平台的 Connector/J 26.7.0，逐个叶子核对全部受管依赖和直接依赖。此模型不编译、不打包、不发布。
2. 默认有效模型逐项核对同一份平台清单，唯一版本变化为 com.mysql:mysql-connector-j。用官方 4.0.2.1 BOM 单独核对 26.10.0，不导入该平台。构建拒绝旧版和未经审核的其他版本。
3. 运行时与构建测试两份 SBOM 各自必须包含 26.10.0，校验文件摘要。继续全量核对 JAR 与扫描报告并执行 CVSS ≥ 7 阻断。
4. PR 不接收 Maven 和 NVD 密钥。公开源码按固定提交提供相同坐标的快照依赖，完整执行项目测试和文档检查。合并后受保护任务仍从空仓库核验已发布的快照。

## Quarkus 认证边界

两条维护线仅提供 Sa-Token、Shiro、原生 JWT 三种用户身份适配器，单个应用选择一种。许可证校验独立为扩展。移除 Spring 适配器及版本覆盖，保留第三方依赖的排除规则和完整平台 BOM 核验。直接和传递依赖、生产和测试源码、两份 SBOM、样例运行包都禁止引入 Spring。

JWT 由应用解析 Bearer，使用 JOSE 库执行 RS256 验签。必须验证签发者、受众、有效期、主体和租户，拒绝身份头回退与租户冲突。Quarkus SecurityIdentity 和 SubjectKit 共用同一个已验证主体。独立样例验证登录、角色、订单创建、支付、发货、越权拒绝与撤销。密钥不得进入源码、日志或报告。
