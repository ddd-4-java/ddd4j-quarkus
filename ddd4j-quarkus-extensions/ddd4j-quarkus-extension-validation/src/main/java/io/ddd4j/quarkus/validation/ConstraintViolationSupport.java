package io.ddd4j.quarkus.validation;

import io.github.easy4j.validation.file.FileValidationResult;
import jakarta.validation.ConstraintValidatorContext;

import java.util.Objects;

/**
 * 统一构造包含失败码的 Bean Validation 约束信息。
 */
final class ConstraintViolationSupport {

    private ConstraintViolationSupport() {
    }

    static boolean accept(FileValidationResult result, String message, ConstraintValidatorContext context) {
        if (result.isValid()) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        String failure = Objects.isNull(result.getFailure()) ? "UNKNOWN" : result.getFailure().name();
        context.buildConstraintViolationWithTemplate(message + " [" + failure + "]")
                .addConstraintViolation();
        return false;
    }
}
