package com.github.dockerjava.zerodep;

import com.github.dockerjava.transport.DockerHttpClient;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.net.URI;
import java.time.Duration;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DockerTransportTest {

    @Test
    void usesOnlyThePlatformTransportForDockerPing() throws Exception {
        String resource = ZerodepDockerHttpClient.class.getName().replace('.', '/') + ".class";
        assertEquals(1, Collections.list(getClass().getClassLoader().getResources(resource)).size());
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/_ping", exchange -> {
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        try (DockerHttpClient client = new ZerodepDockerHttpClient.Builder()
                .dockerHost(URI.create("tcp://127.0.0.1:" + server.getAddress().getPort()))
                .maxConnections(2).sslConfig(null)
                .connectionTimeout(Duration.ofSeconds(5)).responseTimeout(Duration.ofSeconds(5)).build();
             DockerHttpClient.Response response = client.execute(DockerHttpClient.Request.builder()
                     .method(DockerHttpClient.Request.Method.GET).path("/_ping").build())) {
            assertEquals(200, response.getStatusCode());
        } finally {
            server.stop(0);
        }
    }
}
