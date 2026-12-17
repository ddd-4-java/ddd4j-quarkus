package io.ddd4j.quarkus.sample.layered;

import io.quarkus.runtime.Quarkus;
import io.quarkus.runtime.annotations.QuarkusMain;

/** 分层订单入口。默认内存存储，panache 配置启用 H2。 */
@QuarkusMain
public class LayeredOrderApplication {

    /**
     * 无参构造函数。
     */
    public LayeredOrderApplication() {
    }

    /**
     * Quarkus 启动入口。
     *
     * @param args 启动参数（如 {@code -Dquarkus.http.port=8080}）
     */
    public static void main(String[] args) {
        Quarkus.run(args);
    }
}
