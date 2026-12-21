package io.ddd4j.quarkus.sample.panache;

import io.ddd4j.data.crypto.annotation.EncryptField;
import io.ddd4j.data.crypto.handler.Ddd4jFieldCryptoHandler;
import io.ddd4j.data.crypto.strategy.CryptoStrategy;
import io.ddd4j.data.jpa.crypto.JpaEncryptFieldListener;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import cn.hutool.crypto.digest.HmacAlgorithm;
import io.ddd4j.data.crypto.enums.CryptoType;
import io.ddd4j.data.crypto.enums.SymmetricAlgorithmType;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;

/** 仅供测试的映射。密钥仅存在于当前测试 JVM，不安装全局策略。 */
@Entity
@Table(name = "trade_test_note")
public class ProtectedOrderNote {
    @Id
    Long id;

    @EncryptField
    String content;

    private static final JpaEncryptFieldListener LISTENER = listener();

    private static JpaEncryptFieldListener listener() {
        try {
            return new JpaEncryptFieldListener(new Ddd4jFieldCryptoHandler(new FixtureStrategy()));
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException(error);
        }
    }

    private static final class FixtureStrategy implements CryptoStrategy {
        private final SecretKey key;

        FixtureStrategy() throws GeneralSecurityException {
            key = KeyGenerator.getInstance("AES").generateKey();
        }

        @Override
        public CryptoType getType() {
            return CryptoType.INTERNAL;
        }

        @Override
        public <T> String encrypt(T value, SymmetricAlgorithmType type, String mode, String pad,
                                  String secret, String iv, boolean encoded) {
            try {
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.ENCRYPT_MODE, key);
                return "test:" + Base64.getEncoder().encodeToString(cipher.getIV()) + ":"
                        + Base64.getEncoder().encodeToString(cipher.doFinal(value.toString().getBytes(StandardCharsets.UTF_8)));
            } catch (GeneralSecurityException error) {
                throw new IllegalStateException(error);
            }
        }

        @Override
        public <T> T decrypt(String value, SymmetricAlgorithmType type, String mode, String pad,
                             String secret, String iv, boolean encoded, Class<T> resultType) {
            try {
                String[] parts = value.split(":");
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, Base64.getDecoder().decode(parts[1])));
                return resultType.cast(new String(cipher.doFinal(Base64.getDecoder().decode(parts[2])), StandardCharsets.UTF_8));
            } catch (GeneralSecurityException error) {
                throw new IllegalStateException(error);
            }
        }

        @Override
        public <T> String hmac(T value, HmacAlgorithm algorithm, String secret, String iv, boolean encoded) {
            throw new UnsupportedOperationException("The field listener must not request a MAC");
        }
    }

    @PrePersist
    void encrypt() {
        LISTENER.prePersist(this);
    }

    @PostLoad
    void decrypt() {
        LISTENER.postLoad(this);
    }
}
