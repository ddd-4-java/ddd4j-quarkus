package io.ddd4j.quarkus.sample.client.vo;

import lombok.Value;

/**
 * 登录凭据通过响应数据返回，避免字符串被解释为业务消息。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 4.0.x
 */
@Value
public class LoginVO {

    /**
     * 保存登录成功后返回的会话令牌。
     *
     * @param token 登录会话令牌
     */
    public LoginVO(String token) {
        this.token = token;
    }

    String token;
}
