package io.ddd4j.quarkus.auth.satoken;

import cn.dev33.satoken.context.SaTokenContext;
import cn.dev33.satoken.context.model.SaRequest;
import cn.dev33.satoken.context.model.SaResponse;
import cn.dev33.satoken.context.model.SaStorage;
import cn.dev33.satoken.context.model.SaTokenContextModelBox;
import cn.dev33.satoken.exception.SaTokenContextException;
import io.quarkus.arc.Arc;
import io.quarkus.arc.DefaultBean;
import io.quarkus.vertx.http.runtime.CurrentVertxRequest;
import io.vertx.core.http.Cookie;
import io.vertx.ext.web.RoutingContext;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 将上下文和请求暂存数据绑定到 Vert.x HTTP 请求，支持 REST 工作线程切换。
 */
@DefaultBean
@Singleton
class SaTokenVertxRequestContext implements SaTokenContext {

    private static final String CONTEXT_KEY = SaTokenVertxRequestContext.class.getName();
    private static final String STORAGE_PREFIX = CONTEXT_KEY + ".storage.";

    private final CurrentVertxRequest currentRequest;

    @Inject
    SaTokenVertxRequestContext(CurrentVertxRequest currentRequest) {
        this.currentRequest = currentRequest;
    }

    @Override
    public void setContext(SaRequest request, SaResponse response, SaStorage storage) {
        requireContext().put(CONTEXT_KEY, new SaTokenContextModelBox(request, response, storage));
    }

    @Override
    public void clearContext() {
        if (isValid()) {
            currentRequest.getCurrent().remove(CONTEXT_KEY);
        }
    }

    @Override
    public boolean isValid() {
        return Arc.container().requestContext().isActive() && Objects.nonNull(currentRequest.getCurrent());
    }

    @Override
    public SaTokenContextModelBox getModelBox() {
        RoutingContext context = requireContext();
        SaTokenContextModelBox box = context.get(CONTEXT_KEY);
        return Objects.nonNull(box) ? box
                : new SaTokenContextModelBox(new Request(context), new Response(context), new Storage(context));
    }

    private RoutingContext requireContext() {
        if (!isValid()) {
            throw new SaTokenContextException("Sa-Token requires an active Quarkus HTTP request");
        }
        return currentRequest.getCurrent();
    }

    private static final class Request implements SaRequest {
        private final RoutingContext context;

        private Request(RoutingContext context) {
            this.context = context;
        }

        @Override
        public Object getSource() {
            return context.request();
        }

        @Override
        public String getParam(String name) {
            String queryValue = context.request().getParam(name);
            return Objects.nonNull(queryValue) ? queryValue : context.request().formAttributes().get(name);
        }

        @Override
        public Collection<String> getParamNames() {
            return getParamMap().keySet();
        }

        @Override
        public Map<String, String> getParamMap() {
            Map<String, String> parameters = new LinkedHashMap<>();
            context.request().params().forEach(entry -> parameters.putIfAbsent(entry.getKey(), entry.getValue()));
            context.request().formAttributes().forEach(entry -> parameters.putIfAbsent(entry.getKey(), entry.getValue()));
            return parameters;
        }

        @Override
        public String getHeader(String name) {
            return context.request().getHeader(name);
        }

        @Override
        public String getCookieValue(String name) {
            Cookie cookie = context.request().getCookie(name);
            return Objects.isNull(cookie) ? null : cookie.getValue();
        }

        @Override
        public String getCookieFirstValue(String name) {
            return getCookieValue(name);
        }

        @Override
        public String getCookieLastValue(String name) {
            return getCookieValue(name);
        }

        @Override
        public String getRequestPath() {
            return context.request().path();
        }

        @Override
        public String getUrl() {
            return context.request().absoluteURI();
        }

        @Override
        public String getMethod() {
            return context.request().method().name();
        }

        @Override
        public String getHost() {
            return context.request().getHeader("Host");
        }

        @Override
        public Object forward(String path) {
            context.reroute(path);
            return null;
        }
    }

    private static final class Response implements SaResponse {
        private final RoutingContext context;

        private Response(RoutingContext context) {
            this.context = context;
        }

        @Override
        public Object getSource() {
            return context.response();
        }

        @Override
        public SaResponse setStatus(int status) {
            context.response().setStatusCode(status);
            return this;
        }

        @Override
        public SaResponse setHeader(String name, String value) {
            context.response().putHeader(name, value);
            return this;
        }

        @Override
        public SaResponse addHeader(String name, String value) {
            context.response().headers().add(name, value);
            return this;
        }

        @Override
        public Object redirect(String url) {
            return context.redirect(url);
        }
    }

    private static final class Storage implements SaStorage {
        private final RoutingContext context;

        private Storage(RoutingContext context) {
            this.context = context;
        }

        @Override
        public Object getSource() {
            return context;
        }

        @Override
        public Object get(String key) {
            return context.get(STORAGE_PREFIX + key);
        }

        @Override
        public SaStorage set(String key, Object value) {
            context.put(STORAGE_PREFIX + key, value);
            return this;
        }

        @Override
        public SaStorage delete(String key) {
            context.remove(STORAGE_PREFIX + key);
            return this;
        }
    }
}
