package io.ddd4j.quarkus.sample.mybatisplus;

import io.ddd4j.quarkus.sample.testkit.TradeJourney;
import io.ddd4j.quarkus.sample.testkit.TradeMySqlResource;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

/** 使用真实 MySQL 验证 MyBatis-Plus 应用对外的交易契约。 */
@QuarkusTest
@QuarkusTestResource(TradeMySqlResource.class)
class MybatisPlusTradeTest {

    @Test
    void shouldCompleteTradeThroughMySqlHttpApi() {
        TradeJourney.verifyStore();
    }
}
