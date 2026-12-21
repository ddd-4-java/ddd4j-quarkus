# 跨版本开发与验收

## 选择维护线

| 分支 | 平台 | 应用事件 | 构建入口 |
|---|---|---|---|
| feature/3.3.x | DDD4J 2.0.x，JDK 17 和 21 | Jackson 2 | `./mvnw`，Maven 3.9.16 |
| feature/4.0.x 与 master | DDD4J 3.0.x，JDK 21 | Jackson 3 | `./mvnw-quarkus`，Maven 4.0.0-rc-6 |

两条线的 REST 层都使用 Quarkus 3.40.2.1 管理的 Jackson 2。先按[首页](../README.md)准备快照，再从根目录运行完整验证。默认分支使用固定提交的公开源码引导，只有受保护的维护线可以使用私有快照配置。

## 迁移现有业务

- 上传文件时将 Easy4J 的 `FileValidationPolicy` 传给 `QuarkusFileValidator.validateUpload(file, policy)`。原有 `validate` 在 3.3.x 接收 DDD4J 策略，在 4.0.x 接收 Easy4J 策略。3.3.x 的历史检查器仍可拒绝请求。
- 交易事件 `trade.order-placed` 版本 1 保留事件 ID、时间、租户、订单号、金额分和行数。CQRS 保存订单状态快照。两条线各自读回对端实际生成的 JSON，构建后还要核对去除动态 ID 和时间的完整结构。新增字段也需要双向评审。
- 3.3.x 直接补齐上游许可证和 Panache 所需的 TrueLicense 和 Crypto，保留 MQ 测试基础设施的编译期 JUnit 4。业务运行包不得携带 JUnit 或 Testcontainers。
- MyBatis-Plus 和 Jedis 使用共同版本。Tika、AWS SDK、Jackson、指标与加密组件由对应上游管理，按实际应用检查同系列版本。聚合 SBOM 中多个模块出现不同版本时先定位运行包，禁止直接添加扫描排除项。

## 日常检查

```bash
python3 -B scripts/maintenance_parity.py
python3 -B scripts/maintenance_parity.py --peer /path/to/other-checkout
# 在本线全仓 clean verify 后、单独构建 auth-lite 前执行
python3 -B scripts/maintenance_parity.py --packages
```

Security contract 在 PR 和推送时核对本线清单。默认分支推送、每周任务和手动调度再从 GitHub 读取两个维护线提交，运行[跨分支比较](../.github/workflows/maintenance-parity.yml)。比较器只读取对端文件，不运行对端脚本。GitHub 安全扫描由独立的受保护工作流执行。

[清单](../.github/maintenance-parity.json)记录各类排序条目的 SHA-256。新增模块、接口、测试、镜像或策略时，在两条线分别执行 `--peer` 查看差异，同时更新对应实现。确认变更符合预期后，用 `python3 -B scripts/maintenance_parity.py --print-policy` 预览并评审新清单。禁止直接刷新摘要来跳过失败。只有旧上传适配器及其独有拒绝用例从共同集合中单列，3.3.x 的具名门禁仍要求该测试成功。

每周依赖任务从 master 加载候选版本校验器。修改 `scripts/dependencies/` 下的脚本或测试时，三条分支应同步评审。校验器使用每个模块的 Maven 生效模型和解析后的依赖树判断候选补丁是否符合本线约束。

## 双向联调

用两个独立检出目录和两套独立 Maven 仓库执行。设置 `JAVA_HOME_17_X64` 与 `JAVA_HOME_21_X64` 指向对应 JDK，变量名沿用 Actions 约定。使用可丢弃的构建副本，脚本会清理所选模块的构建目录。

```bash
bash scripts/verify-peer-exchange.sh /path/to/33 /path/to/m2-33 /path/to/40 /path/to/m2-40
```

每条线分别签发临时测试许可证，另一条线用公钥验证，并读取对端刚写出的事件。私钥始终由原测试夹具保管，交换目录随脚本退出删除。此步骤补充全仓验证。

## English

Use `validateUpload(file, policy)` with Easy4J on either line. Existing `validate` callers retain their original policy type. The 3.3.x line also applies legacy upload checks. Use `ddd4j-quarkus-samples/scripts/build-auth.sh satoken lite` or `shiro trade` to build the selected application with its branch wrapper.

REST uses Jackson 2 on both lines. The event codecs use Jackson 2 on 3.3.x and Jackson 3 on 4.0.x. Both consume peer order fixtures and check the outgoing schema. Run `scripts/verify-peer-exchange.sh` with two disposable checkouts and their separate Maven repositories to exchange fresh events and verify test licenses in both directions.

Run `python3 -B scripts/maintenance_parity.py --peer /path/to/other-checkout` for a live comparison. After a full build, run `python3 -B scripts/maintenance_parity.py --packages` before rebuilding the lightweight authentication applications. Review both implementations before updating the shared contract digests.

The weekly workflow loads the candidate checker from master. Keep all tracked files under `scripts/dependencies/` in sync across the three branches. The checker compares each module’s effective Maven model and resolved dependency tree against the version policy for that branch.
