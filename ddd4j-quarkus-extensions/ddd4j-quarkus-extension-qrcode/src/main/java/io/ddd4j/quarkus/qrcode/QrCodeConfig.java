package io.ddd4j.quarkus.qrcode;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

/**
 * Quarkus QR code service and HTTP limits.
 */
@ConfigMapping(prefix = "ddd4j.qrcode")
public interface QrCodeConfig {

    /**
     * 是否启用。
     * @return 是否启用
     */
    @WithDefault("true")
    boolean enabled();

    /**
     * 定义并行处理上限。
     * @return 最大并发数
     */
    @WithDefault("8")
    int concurrency();

    /**
     * 最大批次大小。
     * @return 最大批次大小
     */
    @WithDefault("100")
    int maxBatchSize();

    /**
     * 最大上传Bytes。
     * @return 最大上传Bytes
     */
    @WithDefault("10485760")
    int maxUploadBytes();

    /**
     * 读取 Web 端点配置。
     * @return Web 端点配置
     */
    Web web();

    /**
     * Web 接口。
     */
    interface Web {

        /**
         * 是否启用。
         * @return 是否启用
         */
        @WithDefault("false")
        boolean enabled();
    }
}
