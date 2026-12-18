package io.ddd4j.quarkus.sample.testkit;

import io.ddd4j.quarkus.sample.testkit.TradeMySql;
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;
import org.testcontainers.mysql.MySQLContainer;

import java.util.Map;

/** 每个 Quarkus 交易应用在自己的 MySQL 容器上执行 HTTP 契约。 */
public final class TradeMySqlResource implements QuarkusTestResourceLifecycleManager {

    private final MySQLContainer database = TradeMySql.isolated().withDatabaseName("ddd4j_trade");

    /** 供 Quarkus 测试扩展构造独立资源。 */
    public TradeMySqlResource() {
    }

    @Override
    public Map<String, String> start() {
        database.start();
        return Map.of("trade.db.host", database.getHost(),
                "trade.db.port", database.getMappedPort(3306).toString(),
                "trade.db.user", database.getUsername(),
                "trade.db.password", database.getPassword());
    }

    @Override
    public void stop() {
        database.stop();
    }
}
