package io.ddd4j.quarkus.sample.r2dbc;

import io.ddd4j.core.ddd.event.DomainEventPublisher;
import io.ddd4j.quarkus.sample.adapter.http.endpoint.ReactiveTradeApi;
import io.ddd4j.quarkus.sample.adapter.http.response.Reply;
import io.ddd4j.quarkus.sample.bootstrap.ReactiveTradeRuntime;
import io.ddd4j.quarkus.sample.infrastructure.r2dbc.R2dbcTradeSession;
import io.quarkus.runtime.Startup;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import reactor.adapter.JdkFlowAdapter;
import reactor.core.publisher.Mono;

/** 非阻塞商品交易入口。每次订阅由 R2dbcTradeSession 管理连接、事务和租户范围。 */
@Startup
@Singleton
@Path("/api")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class R2dbcTradeResource {

    private final ReactiveTradeApi api;

    /**
     * 组装响应式交易端口，第一次请求订阅时初始化专用示例库。
     *
     * @param url R2DBC 连接地址
     * @param user 数据库用户
     * @param password 数据库口令
     * @param events 提交后发布的领域事件
     */
    @Inject
    public R2dbcTradeResource(@ConfigProperty(name = "trade.db.url") String url,
                                @ConfigProperty(name = "trade.db.user") String user,
                                @ConfigProperty(name = "trade.db.password") String password,
                                DomainEventPublisher events) {
        api = ReactiveTradeRuntime.start(R2dbcTradeSession.open(url, user, password), events);
    }

    private static Uni<Response> respond(Mono<Reply> result) {
        // 由 REST 层订阅，客户端断开后取消信号可沿同一订阅传回事务。
        return Uni.createFrom().publisher(JdkFlowAdapter.publisherToFlowPublisher(result))
                .map(reply -> Response.status(reply.getStatus()).entity(reply.getBody()).build());
    }

    /**
     * 创建商品和初始规格。
     *
     * @param tenant 租户编号
     * @param code   租户内业务编号
     * @param body   请求 JSON 正文
     * @return 提交或回滚完成后的异步响应
     */
    @POST
    @Path("/goods/{code}")
    public Uni<Response> createGoods(@HeaderParam("X-Tenant-Id") String tenant, @PathParam("code") String code, String body) {
        return respond(api.createGoods(tenant, code, body));
    }

    /**
     * 查询指定商品。
     *
     * @param tenant 租户编号
     * @param code   租户内业务编号
     * @return 提交或回滚完成后的异步响应
     */
    @GET
    @Path("/goods/{code}")
    public Uni<Response> goods(@HeaderParam("X-Tenant-Id") String tenant, @PathParam("code") String code) {
        return respond(api.goods(tenant, code));
    }

    /**
     * 创建交易订单。
     *
     * @param tenant 租户编号
     * @param code   租户内业务编号
     * @param body   请求 JSON 正文
     * @return 提交或回滚完成后的异步响应
     */
    @POST
    @Path("/orders/{code}")
    public Uni<Response> placeOrder(@HeaderParam("X-Tenant-Id") String tenant, @PathParam("code") String code, String body) {
        return respond(api.placeOrder(tenant, code, body));
    }

    /**
     * 确认订单支付。
     *
     * @param idempotencyKey 支付请求幂等键
     * @param tenant         租户编号
     * @param orderNo        租户内订单编号
     * @param body           请求 JSON 正文
     * @return 提交或回滚完成后的异步响应
     */
    @POST
    @Path("/orders/{orderNo}/payment")
    public Uni<Response> confirmPayment(@HeaderParam("Idempotency-Key") String idempotencyKey,
                                   @HeaderParam("X-Tenant-Id") String tenant,
                                   @PathParam("orderNo") String orderNo, String body) {
        return respond(api.confirmPayment(idempotencyKey, tenant, orderNo, body));
    }

    /**
     * 取消指定订单。
     *
     * @param tenant  租户编号
     * @param orderNo 租户内订单编号
     * @return 提交或回滚完成后的异步响应
     */
    @POST
    @Path("/orders/{orderNo}/cancel")
    public Uni<Response> cancelOrder(@HeaderParam("X-Tenant-Id") String tenant, @PathParam("orderNo") String orderNo) {
        return respond(api.cancelOrder(tenant, orderNo));
    }

    /**
     * 完成指定订单的履约。
     *
     * @param tenant  租户编号
     * @param orderNo 租户内订单编号
     * @return 提交或回滚完成后的异步响应
     */
    @POST
    @Path("/orders/{orderNo}/fulfill")
    public Uni<Response> fulfillOrder(@HeaderParam("X-Tenant-Id") String tenant, @PathParam("orderNo") String orderNo) {
        return respond(api.fulfillOrder(tenant, orderNo));
    }

    /**
     * 查询指定订单。
     *
     * @param tenant 租户编号
     * @param code   租户内业务编号
     * @return 提交或回滚完成后的异步响应
     */
    @GET
    @Path("/orders/{code}")
    public Uni<Response> order(@HeaderParam("X-Tenant-Id") String tenant, @PathParam("code") String code) {
        return respond(api.order(tenant, code));
    }

    /**
     * 按名称筛选当前租户的商品并分页。
     *
     * @param tenant 请求头提供的租户标识
     * @param name   商品名称
     * @param page   页码，从一开始
     * @param size   每页记录数
     * @return 保留业务状态码和 JSON 正文的响应
     */
    @GET
    @Path("/goods")
    public Uni<Response> pageGoods(@HeaderParam("X-Tenant-Id") String tenant,
                              @QueryParam("name") String name,
                              @QueryParam("page") String page,
                              @QueryParam("size") String size) {
        return respond(api.pageGoods(tenant, name, page, size));
    }

    /**
     * 按交易状态筛选当前租户的订单并分页。
     *
     * @param tenant 请求头提供的租户标识
     * @param state  订单状态
     * @param page   页码，从一开始
     * @param size   每页记录数
     * @return 保留业务状态码和 JSON 正文的响应
     */
    @GET
    @Path("/orders")
    public Uni<Response> pageOrders(@HeaderParam("X-Tenant-Id") String tenant,
                               @QueryParam("state") String state,
                               @QueryParam("page") String page,
                               @QueryParam("size") String size) {
        return respond(api.pageOrders(tenant, state, page, size));
    }

    /**
     * 按商品编码列表加载商品及规格。
     *
     * @param tenant 请求头提供的租户标识
     * @param body   商品编码数组
     * @return 保留业务状态码和 JSON 正文的响应
     */
    @POST
    @Path("/goods/query/batch")
    public Uni<Response> batchGoods(@HeaderParam("X-Tenant-Id") String tenant,
                               String body) {
        return respond(api.batchGoods(tenant, body));
    }

    /**
     * 修改商品名称。
     *
     * @param tenant 请求头提供的租户标识
     * @param code   租户内商品编码
     * @param body   含新名称的商品变更请求
     * @return 保留业务状态码和 JSON 正文的响应
     */
    @PUT
    @Path("/goods/{code}")
    public Uni<Response> rename(@HeaderParam("X-Tenant-Id") String tenant,
                           @PathParam("code") String code,
                           String body) {
        return respond(api.rename(tenant, code, body));
    }

    /**
     * 调整商品的上下架状态。
     *
     * @param tenant 请求头提供的租户标识
     * @param code   租户内商品编码
     * @param body   商品上下架请求
     * @return 保留业务状态码和 JSON 正文的响应
     */
    @PUT
    @Path("/goods/{code}/sale")
    public Uni<Response> changeSale(@HeaderParam("X-Tenant-Id") String tenant,
                               @PathParam("code") String code,
                               String body) {
        return respond(api.changeSale(tenant, code, body));
    }

    /**
     * 向商品批量添加规格。
     *
     * @param tenant 请求头提供的租户标识
     * @param code   租户内商品编码
     * @param body   新增规格列表
     * @return 保留业务状态码和 JSON 正文的响应
     */
    @POST
    @Path("/goods/{code}/skus")
    public Uni<Response> addSkus(@HeaderParam("X-Tenant-Id") String tenant,
                            @PathParam("code") String code,
                            String body) {
        return respond(api.addSkus(tenant, code, body));
    }

    /**
     * 批量修改同一商品的规格价格。
     *
     * @param tenant 请求头提供的租户标识
     * @param code   租户内商品编码
     * @param body   规格编码与新价格的映射
     * @return 保留业务状态码和 JSON 正文的响应
     */
    @PUT
    @Path("/goods/{code}/skus/prices")
    public Uni<Response> changePrices(@HeaderParam("X-Tenant-Id") String tenant,
                                 @PathParam("code") String code,
                                 String body) {
        return respond(api.changePrices(tenant, code, body));
    }

    /**
     * 移除商品中的指定规格。
     *
     * @param tenant  请求头提供的租户标识
     * @param code    租户内商品编码
     * @param skuCode 待移除的规格编码
     * @return 保留业务状态码和 JSON 正文的响应
     */
    @DELETE
    @Path("/goods/{code}/skus/{skuCode}")
    public Uni<Response> removeSku(@HeaderParam("X-Tenant-Id") String tenant,
                              @PathParam("code") String code,
                              @PathParam("skuCode") String skuCode) {
        return respond(api.removeSku(tenant, code, skuCode));
    }

    /**
     * 按商品编码逻辑删除商品。
     *
     * @param tenant 请求头提供的租户标识
     * @param code   租户内商品编码
     * @return 保留业务状态码和 JSON 正文的响应
     */
    @DELETE
    @Path("/goods/{code}")
    public Uni<Response> deleteGoods(@HeaderParam("X-Tenant-Id") String tenant,
                                @PathParam("code") String code) {
        return respond(api.deleteGoods(tenant, code));
    }
}
