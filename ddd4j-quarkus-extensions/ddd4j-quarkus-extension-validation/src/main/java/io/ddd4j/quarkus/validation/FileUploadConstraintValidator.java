package io.ddd4j.quarkus.validation;

import io.github.easy4j.validation.file.FileValidationPolicy;
import io.github.easy4j.validation.file.FileValidationResult;
import jakarta.inject.Inject;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.jboss.resteasy.reactive.multipart.FileUpload;

/**
 * 单个 Quarkus REST 上传文件约束校验器。
 */
public class FileUploadConstraintValidator implements ConstraintValidator<ValidFileUpload, FileUpload> {

    /** 构造 FileUploadConstraintValidator 实例。 */
    public FileUploadConstraintValidator() {
    }

    @Inject
    QuarkusFileValidator fileValidator;

    private FileValidationPolicy policy;
    private String message;

    @Override
    public void initialize(ValidFileUpload annotation) {
        this.policy = ValidationPolicyFactory.from(annotation);
        this.message = annotation.message();
    }

    @Override
    public boolean isValid(FileUpload value, ConstraintValidatorContext context) {
        FileValidationResult result = fileValidator.validateUpload(value, policy);
        return ConstraintViolationSupport.accept(result, message, context);
    }
}
