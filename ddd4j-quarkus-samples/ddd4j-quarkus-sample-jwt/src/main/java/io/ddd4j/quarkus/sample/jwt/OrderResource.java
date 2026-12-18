package io.ddd4j.quarkus.sample.jwt;

import io.ddd4j.core.subject.Subject;
import io.ddd4j.core.util.SubjectKit;
import io.ddd4j.quarkus.sample.domain.order.model.aggregate.Order;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Singleton;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/** 在单进程订单聚合上验证租户、角色、操作权限与买家归属。 */
@Path("/orders")
@Singleton
@Produces(MediaType.TEXT_PLAIN)
public class OrderResource {
    private final Map<String, Order> orders = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong();

    @ConfigProperty(name = "demo.trade")
    boolean trade;

    /** 创建独立的演示仓储。 */
    public OrderResource() {
    }

    private String key(long id) {
        if (!trade) {
            throw new NotFoundException();
        }
        return SubjectKit.getSubject().getPrincipal().getProfile().get("tenantId") + "/" + id;
    }

    /**
     * 为当前买家创建订单。
     * @return 订单编号
     */
    @POST
    @RolesAllowed("buyer")
    public String create() {
        String user = SubjectKit.getSubject().getPrincipal().getLoginId().toString();
        long id = sequence.incrementAndGet();
        Order order = Order.create("JWT-" + id, user, user);
        order.setId(id);
        orders.put(key(id), order);
        return Long.toString(id);
    }

    /**
     * 支付本人的订单。
     * @param id 订单编号
     * @return 支付后状态
     */
    @POST
    @Path("{id}/pay")
    @RolesAllowed("buyer")
    public String pay(@PathParam("id") long id) {
        return change(id, true);
    }

    /**
     * 为当前租户发货。
     * @param id 订单编号
     * @return 发货后状态
     */
    @POST
    @Path("{id}/ship")
    @RolesAllowed("operator")
    public String ship(@PathParam("id") long id) {
        return change(id, false);
    }

    private String change(long id, boolean pay) {
        Order order = orders.get(key(id));
        if (Objects.isNull(order)) {
            throw new NotFoundException();
        }
        Subject subject = SubjectKit.getSubject();
        if (!subject.isPermitted(pay ? "pay" : "ship")
                || (pay && !subject.isAuthenticated(order.getBuyerId()))) {
            throw new ForbiddenException();
        }
        synchronized (order) {
            try {
                if (pay) {
                    order.pay();
                } else {
                    order.ship();
                }
                return order.getStatus().name();
            } catch (IllegalStateException conflict) {
                throw new WebApplicationException(409);
            }
        }
    }
}
