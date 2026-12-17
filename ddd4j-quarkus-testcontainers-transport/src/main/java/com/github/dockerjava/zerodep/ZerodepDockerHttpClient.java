package com.github.dockerjava.zerodep;

import com.github.dockerjava.httpclient5.ApacheDockerHttpClient;
import com.github.dockerjava.transport.DockerHttpClient;
import com.github.dockerjava.transport.SSLConfig;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;

/**
 * 保留 Testcontainers 2.0.5 编译时绑定的传输类名和返回类型。
 * 使用 docker-java 的非内嵌实现，让平台 BOM 管理 HttpComponents 安全补丁。
 * 上游允许直接选择传输实现后应移除此兼容入口。
 */
public final class ZerodepDockerHttpClient implements DockerHttpClient {

    private final ApacheDockerHttpClient client;

    private ZerodepDockerHttpClient(ApacheDockerHttpClient client) {
        this.client = client;
    }

    @Override
    public Response execute(Request request) {
        return client.execute(request);
    }

    @Override
    public void close() throws IOException {
        client.close();
    }

    /** 与 DockerClientProviderStrategy 的二进制调用约定保持一致。 */
    public static final class Builder {

        private final ApacheDockerHttpClient.Builder builder = new ApacheDockerHttpClient.Builder();

        /** 创建独立的连接配置。 */
        public Builder() {
        }

        /**
         * 配置守护进程地址。
         * @param host Docker 端点
         * @return 当前构建器
         */
        public Builder dockerHost(URI host) {
            builder.dockerHost(host);
            return this;
        }

        /**
         * 保留远程 Docker 的证书校验配置。
         * @param config TLS 配置
         * @return 当前构建器
         */
        public Builder sslConfig(SSLConfig config) {
            builder.sslConfig(config);
            return this;
        }

        /**
         * 配置连接池上限。
         * @param count 最大连接数
         * @return 当前构建器
         */
        public Builder maxConnections(int count) {
            builder.maxConnections(count);
            return this;
        }

        /**
         * 配置建连超时。
         * @param timeout 等待建连的最长时间
         * @return 当前构建器
         */
        public Builder connectionTimeout(Duration timeout) {
            builder.connectionTimeout(timeout);
            return this;
        }

        /**
         * 配置响应超时。
         * @param timeout 等待响应的最长时间
         * @return 当前构建器
         */
        public Builder responseTimeout(Duration timeout) {
            builder.responseTimeout(timeout);
            return this;
        }

        /**
         * 使用平台管理的 HTTP 客户端建立传输实例。
         * @return 可关闭的 Docker 传输
         */
        public ZerodepDockerHttpClient build() {
            return new ZerodepDockerHttpClient(builder.build());
        }
    }
}
