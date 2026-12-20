package io.ddd4j.quarkus.auth.satoken;

import cn.dev33.satoken.config.SaTokenConfig;
import cn.dev33.satoken.context.SaTokenContext;
import cn.dev33.satoken.dao.SaTokenDao;
import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.exception.NotRoleException;
import cn.dev33.satoken.exception.SaTokenException;
import cn.dev33.satoken.json.SaJsonTemplate;
import cn.dev33.satoken.stp.StpInterface;
import cn.dev33.satoken.stp.StpLogic;
import cn.dev33.satoken.strategy.SaAnnotationStrategy;
import io.ddd4j.auth.satoken.config.SaTokenRuntimeRegistration;
import io.ddd4j.auth.satoken.handler.SaInternalCheckHandler;
import io.ddd4j.auth.satoken.handler.SaMixCheckLoginHandler;
import io.ddd4j.auth.satoken.subject.SaTokenDataAccessAudit;
import io.ddd4j.auth.satoken.subject.SaTokenDataIdentity;
import io.ddd4j.auth.satoken.subject.SaTokenDataSubjectProvider;
import io.ddd4j.auth.satoken.subject.SaTokenSubjectProvider;
import io.ddd4j.core.api.ApiCode;
import io.ddd4j.core.api.R;
import io.ddd4j.core.exception.AuthenticationException;
import io.ddd4j.core.exception.AuthorizationException;
import io.ddd4j.core.subject.SubjectDataProvider;
import io.ddd4j.core.subject.SubjectProvider;
import io.ddd4j.core.util.SubjectKitRegistrationScope;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import io.quarkus.vertx.http.runtime.CurrentVertxRequest;
import io.vertx.ext.web.RoutingContext;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.ws.rs.container.ResourceInfo;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import org.jboss.resteasy.reactive.server.ServerExceptionMapper;
import org.jboss.resteasy.reactive.server.ServerRequestFilter;

import java.lang.reflect.Method;
import java.util.Objects;

/**
 * 注册 Quarkus 请求上下文、主体提供者、权限桥和 HTTP 鉴权错误响应。
 */
@ApplicationScoped
public class Ddd4jSaTokenQuarkusConfig {

    /**
     * 创建 Quarkus 的 Sa-Token 运行时装配。
     */
    public Ddd4jSaTokenQuarkusConfig() {
    }

    @Inject
    SaTokenQuarkusMapping mapping;

    @Inject
    CurrentVertxRequest currentRequest;

    @Inject
    Event<SaTokenDataAccessAudit> auditEvents;

    private SaTokenRuntimeRegistration runtime;
    private SubjectKitRegistrationScope subjects;

    void onStart(@Observes StartupEvent event, SubjectProvider subjectProvider,
                 SaTokenContext context, Instance<SaTokenConfig> config, Instance<StpLogic> logic,
                 Instance<StpInterface> permissions, Instance<SubjectDataProvider> subjectData,
                 Instance<SaTokenDao> dao, Instance<SaJsonTemplate> jsonTemplate,
                 SaMixCheckLoginHandler mixCheck, SaInternalCheckHandler internalCheck) {
        runtime = SaTokenRuntimeRegistration.builder()
                .context(context)
                .nativeConfig(optional(config))
                .security(mapping.enabled() ? mapping.securityProperties() : null)
                .customLogic(optional(logic))
                .customPermissions(optional(permissions))
                .subjectData(optional(subjectData))
                .dao(optional(dao))
                .jsonTemplate(optional(jsonTemplate))
                .build();
        runtime.start();
        subjects = new SubjectKitRegistrationScope(subjectProvider);
        subjects.start();
        SaAnnotationStrategy.instance.registerAnnotationHandler(mixCheck);
        SaAnnotationStrategy.instance.registerAnnotationHandler(internalCheck);
    }

    void onStop(@Observes ShutdownEvent event) {
        if (Objects.nonNull(subjects)) {
            subjects.close();
        }
        if (Objects.nonNull(runtime)) {
            runtime.close();
        }
    }

    private static <T> T optional(Instance<T> instance) {
        return instance.isUnsatisfied() ? null : instance.get();
    }

    /**
     * 创建 Ddd4j 的 Sa-Token 主体提供者。
     *
     * @return 主体提供者
     */
    @Produces
    @Singleton
    public SubjectProvider subjectProvider() {
        return mapping.dataContextEnabled() ? new SaTokenDataSubjectProvider() : new SaTokenSubjectProvider();
    }

    /**
     * 提供多账号混合登录注解处理器。
     *
     * @return 注解处理器
     */
    @Produces
    @Singleton
    public SaMixCheckLoginHandler saMixCheckLoginHandler() {
        return new SaMixCheckLoginHandler();
    }

    /**
     * 提供内部 API Key 注解处理器。
     *
     * @return 注解处理器
     */
    @Produces
    @Singleton
    public SaInternalCheckHandler saInternalCheckHandler() {
        return new SaInternalCheckHandler();
    }

    @ServerRequestFilter
    void checkAnnotations(ResourceInfo resource) {
        if (!mapping.dataContextEnabled() && !mapping.annotationInterceptorEnabled()) {
            return;
        }
        Method method = Objects.nonNull(resource) ? resource.getResourceMethod() : null;
        if (mapping.dataContextEnabled()) {
            bindDataContext(method);
        }
        if (mapping.annotationInterceptorEnabled() && Objects.nonNull(method)) {
            SaAnnotationStrategy.instance.checkMethodAnnotation.accept(method);
        }
    }

    private void bindDataContext(Method method) {
        SaTokenDataIdentity identity = SaTokenDataIdentity.bindCurrentRequest();
        if (Objects.isNull(identity)) {
            return;
        }
        RoutingContext request = currentRequest.getCurrent();
        String operation = Objects.nonNull(method)
                ? method.getDeclaringClass().getName() + "#" + method.getName() : null;
        // 请求结束后读取最终状态，REST 的线程切换不影响本次审计。
        request.addEndHandler(result -> SaTokenDataAccessAudit.publish(identity,
                request.request().method().name(), operation, request.response().getStatusCode(), auditEvents::fire));
        identity.requireMatchingTargets(request.request().headers()::getAll);
    }

    @ServerExceptionMapper
    Response authenticationFailed(AuthenticationException exception) {
        return response(401, R.of(ApiCode.UNAUTHORIZED));
    }

    @ServerExceptionMapper
    Response authorizationFailed(AuthorizationException exception) {
        return response(403, R.of(ApiCode.FORBIDDEN));
    }

    private static Response response(int status, R<?> body) {
        return Response.status(status).type(MediaType.APPLICATION_JSON_TYPE).entity(body).build();
    }

    /**
     * 保留 Sa-Token 错误码，区分未认证和授权拒绝。
     */
    @Provider
    @Singleton
    public static class SaTokenExceptionMapper implements ExceptionMapper<SaTokenException> {

        /**
         * 创建原生 Sa-Token 异常映射器。
         */
        public SaTokenExceptionMapper() {
        }

        @Override
        public Response toResponse(SaTokenException exception) {
            if (exception instanceof NotPermissionException || exception instanceof NotRoleException) {
                return response(403, R.of(exception.getCode(), exception.getMessage()));
            }
            String message = exception instanceof NotLoginException
                    ? ApiCode.UNAUTHORIZED.getDesc() : exception.getMessage();
            return response(401, R.of(exception.getCode(), message));
        }
    }
}
