package io.ddd4j.quarkus.validation;

import io.ddd4j.extension.validation.FileValidationPolicy;
import io.ddd4j.extension.validation.FileValidationResult;
import io.ddd4j.extension.validation.FileValidationService;
import io.github.easy4j.validation.file.DefaultUploadFile;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.resteasy.reactive.multipart.FileUpload;

import java.nio.file.Files;
import java.util.Objects;

/**
 * Quarkus 上传文件的编程式校验入口。
 */
@ApplicationScoped
public class QuarkusFileValidator {

    /** 构造 QuarkusFileValidator 实例。 */
    public QuarkusFileValidator() {
    }

    @Inject
    FileValidationService validationService;

    @Inject
    io.github.easy4j.validation.file.FileValidationService easy4jValidationService;

    /**
     * 校验 Quarkus 上传文件。
     *
     * @param fileUpload 上传文件，可以为空
     * @param policy     校验策略
     * @return 校验结果
     */
    public FileValidationResult validate(FileUpload fileUpload, FileValidationPolicy policy) {
        Objects.requireNonNull(policy, "policy must not be null");
        return validationService.validate(Objects.isNull(fileUpload) ? null : new QuarkusFileUploadAdapter(fileUpload),
                policy);
    }

    /**
     * 使用 Easy4J 策略校验文件，与 {@link ValidFileUpload} 共享内容检查器。
     *
     * @param fileUpload 上传文件，可以为空
     * @param policy Easy4J 校验策略
     * @return 校验结果
     * @since 3.3.x
     */
    public io.github.easy4j.validation.file.FileValidationResult validateUpload(
            FileUpload fileUpload, io.github.easy4j.validation.file.FileValidationPolicy policy) {
        Objects.requireNonNull(policy, "policy must not be null");
        return easy4jValidationService.validate(
                Objects.isNull(fileUpload) ? null : new DefaultUploadFile(
                        fileUpload.name(), fileUpload.fileName(), fileUpload.contentType(), fileUpload.size(),
                        () -> Files.newInputStream(fileUpload.filePath())), policy);
    }
}
