package io.ddd4j.quarkus.validation;

import io.github.easy4j.validation.file.DefaultUploadFile;
import io.github.easy4j.validation.file.FileValidationPolicy;
import io.github.easy4j.validation.file.FileValidationResult;
import io.github.easy4j.validation.file.FileValidationService;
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

    /**
     * 无参构造函数。
     */
    public QuarkusFileValidator() {
    }

    @Inject
    FileValidationService validationService;

    /**
     * 校验 Quarkus 上传文件。
     *
     * @param fileUpload 上传文件，可以为空
     * @param policy     校验策略
     * @return 校验结果
     */
    public FileValidationResult validate(FileUpload fileUpload, FileValidationPolicy policy) {
        return validateUpload(fileUpload, policy);
    }

    /**
     * 两条维护线共用的 Easy4J 校验入口，与上传注解使用相同的内容检查器。
     *
     * @param fileUpload 上传文件，允许为空
     * @param policy 校验策略
     * @return 文件校验结果
     */
    public FileValidationResult validateUpload(FileUpload fileUpload, FileValidationPolicy policy) {
        Objects.requireNonNull(policy, "policy must not be null");
        return validationService.validate(
                Objects.isNull(fileUpload) ? null : new DefaultUploadFile(
                        fileUpload.name(), fileUpload.fileName(), fileUpload.contentType(), fileUpload.size(),
                        () -> Files.newInputStream(fileUpload.filePath())), policy);
    }
}
