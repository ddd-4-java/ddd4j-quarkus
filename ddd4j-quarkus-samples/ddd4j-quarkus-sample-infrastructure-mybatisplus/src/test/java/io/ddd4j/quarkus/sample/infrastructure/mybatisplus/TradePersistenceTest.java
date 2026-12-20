package io.ddd4j.quarkus.sample.infrastructure.mybatisplus;

import io.ddd4j.quarkus.sample.domain.trade.repository.TradeSession;
import io.ddd4j.quarkus.sample.infrastructure.TradeDatabase;
import io.ddd4j.quarkus.sample.testkit.TradeMySql;
import io.ddd4j.quarkus.sample.testkit.TradePersistenceAssertions;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** 每个模块只加载自身的 SPI，用独立的 MySQL 验证同一套交易行为。 */
@Testcontainers
class TradePersistenceTest {
    @Container
    static final MySQLContainer MYSQL = TradeMySql.isolated();

    @Test
    void shouldPersistTheSameTradeAcrossTransactions() {
        try (TradeSession.Transactions transactions = TradeDatabase.open(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())) {
            TradePersistenceAssertions.verify(transactions);
        }
    }
}
