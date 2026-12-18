package io.ddd4j.quarkus.sample.auth.shiro;

import io.ddd4j.quarkus.sample.shiro.ShiroSessions;
import io.ddd4j.quarkus.sample.testkit.SessionJourney;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.interceptor.InvocationContext;
import org.apache.shiro.subject.ExecutionException;
import org.apache.shiro.util.ThreadContext;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 验证真实 HTTP 登录、跨请求会话恢复、授权与注销，防止只启动成功却无法使用的示例。
 */
@QuarkusTest
class AuthJourneyTest {

    @Inject
    ShiroSessions runtime;

    @ConfigProperty(name = "sample.auth.lite", defaultValue = "false")
    boolean lite;

    @ConfigProperty(name = "trade.alice-key")
    Optional<String> writer;

    @ConfigProperty(name = "trade.bob-key")
    Optional<String> reader;

    private SessionJourney journey;

    @BeforeEach
    void setUp() {
        journey = new SessionJourney("X-Session-Id", lite, writer.orElse(""), reader.orElse(""));
    }

    @Test
    void loginShouldRestoreOnlyItsOwnSessionAndLogoutShouldRevokeToken() {
        journey.verifySession();
    }

    @Test
    void interleavedSessionsAndExceptionalRequestShouldRemainIsolated() {
        String aliceToken = journey.login("alice");
        String bobToken = journey.login("bob");
        try {
            journey.assertCurrentUser(aliceToken, "alice");
            journey.assertCurrentUser(bobToken, "bob");
            journey.assertCurrentUser(aliceToken, "alice");

            assertExceptionalInvocationRestoresThreadState(aliceToken);
            journey.assertCurrentUser(bobToken, "bob");
            journey.assertCurrentUser(aliceToken, "alice");
        } finally {
            journey.logout(aliceToken);
            journey.logout(bobToken);
        }
    }

    private void assertExceptionalInvocationRestoresThreadState(String aliceToken) {
        assertNull(ThreadContext.getSubject());
        long testThreadId = Thread.currentThread().threadId();
        AtomicLong invocationThreadId = new AtomicLong();
        InvocationContext invocation = (InvocationContext) Proxy.newProxyInstance(
                InvocationContext.class.getClassLoader(),
                new Class<?>[]{InvocationContext.class},
                (proxy, method, arguments) -> {
                    if ("proceed".equals(method.getName())) {
                        invocationThreadId.set(Thread.currentThread().threadId());
                        assertEquals("alice", ThreadContext.getSubject().getPrincipal());
                        throw new IllegalStateException("sample auth request failed");
                    }
                    return null;
                });

        ExecutionException exception = assertThrows(
                ExecutionException.class, () -> runtime.invoke(invocation, aliceToken));
        IllegalStateException cause = assertInstanceOf(IllegalStateException.class, exception.getCause());
        assertEquals("sample auth request failed", cause.getMessage());
        assertEquals(testThreadId, invocationThreadId.get());
        assertNull(ThreadContext.getSubject());
    }
}
