# Security gate 验收约定

master 不构建 Java。每周一 03:23 UTC 或手动运行 Security gate 时，按受保护的维护线分派，绑定并复核 HEAD、运行编号、结果和报告。两条线可并行，同一条线串行更新漏洞库，任一失败不取消另一条。维护线受保护的 push 也独立执行。

- 所有 PR 和普通推送执行只读 Security contract。特权扫描只允许本仓受保护的 feature/3.3.x 和 feature/4.0.x。禁止 pull_request_target、打印密钥、上传设置或 Maven 原始日志。
- NVD_API_KEY 仅由 ddd4j-security-scan 环境提供，环境限定上述两个分支。更新任务不检出仓库，只向更新步骤注入该变量。必须更新成功，缓存仅加速。缺密钥或缺库直接失败。
- 受保护项目构建只使用只读 MAVEN_SETTINGS_XML 和本次任务的空 Maven 仓库。3.3.x 使用 JDK 17 和 Maven 3，4.0.x 使用 JDK 21 和 mvnw-quarkus。使用真实构件生成运行时和含测试、provided、system 的两套 CycloneDX JSON/XML。
- Dependency-Check 包含测试及 provided 依赖，CVSS ≥ 7、分析错误、报告缺失、空依赖或 SARIF 发布失败均阻断。只上传校验过的七项报告与绑定提交的校验清单。漏洞导致的失败仍保留报告并尝试上传 SARIF。
- 单独的周依赖维护继续枚举全部分支，项目步骤不得接触 NVD 密钥或写令牌。项目外的发布任务仅接收受保护线的合格 POM 变更。
- 防删除、防强推和 Security contract 为三条线的必要保护，无绕过账号。独立审批待有第二名合资格审查者后启用。合同检查成功不能代替指定 SHA 的完整扫描。

## 完整性验收

两个 SBOM 中的每个 JAR 均从本次安装仓库按坐标、版本和 classifier 取出。存在 SBOM 哈希时必须匹配。每个 JAR 的 SHA-256 必须出现在扫描报告的主依赖或关联依赖中。纯 POM 只核对安装文件。缺项直接失败，即使 Maven 返回成功也不能放行。

Quarkus Hibernate Validator SPI 仅提供构建项。按已核查的 JAR 指纹移除错误关联的 Hibernate Validator 产品标识，保留 Quarkus 产品标识、验证器实现及全部 CVE。替换 JAR 后须重新核查。禁止按漏洞编号、严重性或整个依赖系列过滤。
