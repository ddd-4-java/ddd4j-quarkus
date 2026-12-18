package io.ddd4j.quarkus.sample.testkit;

import org.testcontainers.mysql.MySQLContainer;

import java.util.Map;

/** 为每个测试类分配独立 MySQL，不占用宿主的持久数据卷。 */
public final class TradeMySql {

    private TradeMySql() {
    }

    /**
     * 将数据、套接字和临时文件限制在本容器的内存文件系统内。
     * 事务提交后可跨连接重读，容器结束时自动释放全部测试数据。
     *
     * @return 由 JUnit Testcontainers 扩展启动和关闭的 MySQL 实例
     */
    public static MySQLContainer isolated() {
        return new MySQLContainer("mysql:8.0.36").withTmpFs(Map.of(
                "/var/lib/mysql", "rw,size=768m",
                "/var/run/mysqld", "rw,size=16m",
                "/tmp", "rw,size=64m"));
    }
}
