package io.ddd4j.quarkus.sample.infrastructure.mybatis.repository;

import io.ddd4j.data.mybatis.repository.MybatisAggregateRepository;
import io.ddd4j.quarkus.sample.domain.trade.model.TradeOrder;
import io.ddd4j.quarkus.sample.domain.trade.query.TradeOrderQuery;
import io.ddd4j.quarkus.sample.domain.trade.repository.TradeOrderRepository;
import io.ddd4j.quarkus.sample.infrastructure.mybatis.entity.TradeOrderPO;
import io.ddd4j.quarkus.sample.infrastructure.mybatis.mapper.TradeOrderMapper;

/**
 * MyBatis 的订单快照与状态变更仓储。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 3.3.x
 */
public interface MybatisTradeOrderRepository extends TradeOrderRepository,
        MybatisAggregateRepository<TradeOrderMapper, TradeOrder, TradeOrderPO, TradeOrderQuery, Long> {
}
