package io.ddd4j.quarkus.sample.adapter.http.response;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.Value;

/**
 * 框架适配层传输的 HTTP 状态码与 JSON。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 3.3.x
 */
@Value
public class Reply {

    /**
     * 保存一次交易请求的返回状态和 JSON 正文。
     *
     * @param status HTTP 状态码
     * @param payload 已按公开契约组装的响应体
     */
    public Reply(int status, JsonNode payload) {
        this.status = status;
        this.payload = payload;
    }

    /**
     * HTTP 响应状态码。
     */
    private int status;
    /**
     * 待返回的 JSON 响应正文。
     */
    private JsonNode payload;

    /**
     * 获取序列化后的响应正文。
     *
     * @return 响应 JSON 正文
     */
    public String getBody() {
        return payload.toString();
    }
}
