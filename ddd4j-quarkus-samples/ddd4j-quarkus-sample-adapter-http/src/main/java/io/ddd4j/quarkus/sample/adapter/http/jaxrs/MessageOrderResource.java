package io.ddd4j.quarkus.sample.adapter.http.jaxrs;

import io.ddd4j.quarkus.sample.app.message.ConsumedOrderProjection;
import io.ddd4j.quarkus.sample.app.message.MessageOrderService;
import io.ddd4j.quarkus.sample.client.order.OrderClientService.CreateOrderRequest;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.Map;

/** HTTP 创建与异步消费分离，查询只读取监听器收到的消息。 */
public abstract class MessageOrderResource {
    private final MessageOrderService service;
    private final ConsumedOrderProjection projection;

    /**
     * 装配订单资源。
     *
     * @param service 发布订单的应用服务
     * @param projection 当前消费者的读模型
     */
    protected MessageOrderResource(MessageOrderService service, ConsumedOrderProjection projection) {
        this.service = service;
        this.projection = projection;
    }

    /**
     * 校验请求并创建订单。
     *
     * @param request 订单参数
     * @return 新建订单或参数错误
     */
    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response create(CreateOrderRequest request) {
        try {
            return Response.ok(service.create(request)).build();
        } catch (IllegalArgumentException invalid) {
            return Response.status(Response.Status.BAD_REQUEST).entity(Map.of("message", invalid.getMessage())).build();
        }
    }

    /**
     * 读取消费者投影。
     *
     * @param id 创建接口返回的订单标识
     * @return 已消费的事件摘要，尚未收到时返回 404
     */
    @GET
    @Path("/{id}/projection")
    @Produces(MediaType.APPLICATION_JSON)
    public Response projection(@PathParam("id") String id) {
        return projection.find(id).map(event -> Response.ok(Map.of(
                "orderId", event.getOrderId(), "orderNo", event.getOrderNo(),
                "buyerName", event.getBuyerName(), "topic", event.getTopic(), "tag", event.getTag())).build())
                .orElseGet(() -> Response.status(Response.Status.NOT_FOUND).build());
    }
}
