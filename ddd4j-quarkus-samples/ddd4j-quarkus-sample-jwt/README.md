# 原生 JWT 与订单交易

在仓库根目录执行以下命令。示例默认只绑定本机。使用独立临时口令，避免将口令或令牌放入命令行参数、终端输出和版本库。

```bash
./mvnw-quarkus -pl :ddd4j-quarkus-sample-jwt -am clean verify -DskipTests=false
python3 -B scripts/verify-jwt-runner.py
```

第二条命令分别启动两个独立 JVM，生成临时口令，验证匿名拒绝、登录、身份、撤销和交易，再关闭进程。手工运行时，在当前终端配置口令并启动服务。

```bash
export DEMO_PASSWORD_ALICE="$(openssl rand -hex 24)"
export DEMO_PASSWORD_BOB="$(openssl rand -hex 24)"
java -jar ddd4j-quarkus-samples/ddd4j-quarkus-sample-jwt/target/quarkus-app/quarkus-run.jar &
pid=$!
```

等待 8080 端口可用后，在同一终端执行。alice 是买家，bob 是发货员。将启动命令加上环境变量 `DEMO_TRADE=false` 可切换到轻量认证，订单接口返回 404。未设置口令的账号不能登录。

```bash
base=http://127.0.0.1:8080
jwt_login() {
    printf '%s' "$2" | curl -fsS --data-urlencode "user=$1" --data-urlencode password@- "$base/login"
}
jwt_call() {
    printf 'Authorization: Bearer %s\n' "$1" | curl -fsS -H @- -X "$2" "$base/$3"
}
buyer=$(jwt_login alice "$DEMO_PASSWORD_ALICE")
jwt_call "$buyer" GET me
order=$(jwt_call "$buyer" POST orders)
jwt_call "$buyer" POST "orders/$order/pay"
operator=$(jwt_login bob "$DEMO_PASSWORD_BOB")
jwt_call "$operator" POST "orders/$order/ship"
jwt_call "$buyer" POST logout
jwt_call "$operator" POST logout
kill "$pid"
unset buyer operator DEMO_PASSWORD_ALICE DEMO_PASSWORD_BOB
```

支付和发货依次返回 PAID、SHIPPED。重复发货返回 409。测试中的 carol 属于同租户，不能支付 alice 的订单，返回 403。mallory 属于另一租户，查询该订单返回 404。

## 应用接入

只依赖 `ddd4j-quarkus-auth-jwt`，与 Sa-Token、Shiro 三选一。默认验证器要求 `ddd4j.jwt.public-key` 为 Base64 编码的 X.509 RSA 公钥，`ddd4j.jwt.issuer` 和 `ddd4j.jwt.audience` 必须与签发方约定一致。切换验证密钥后重启，或提供自己的 CDI JwtVerifier 生产者接入轮换和撤销服务。Web 和 Full Profile 不再默认启用 JWT。

只接受 RS256，要求 iss、aud、sub、exp、jti 和 tenantId，存在 nbf 时检查生效时间。身份来自 sub，groups 映射角色，permissions 映射权限。site 等租户头与签名声明不一致时返回 401。旧的 uid / utype 请求头不会建立身份。没有有效身份时检查 isAuthenticated()，不能依据非空主体判断登录。

示例每次启动创建临时 RSA 密钥，签发五分钟令牌，订单和撤销状态只存在于当前进程。生产系统应使用受保护的密钥、独立账号服务、共享撤销存储和持久化事务。
