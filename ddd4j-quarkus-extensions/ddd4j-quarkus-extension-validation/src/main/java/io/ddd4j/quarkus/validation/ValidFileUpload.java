package io.ddd4j.quarkus.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 校验 Quarkus REST 上传文件的扩展名、大小、MIME 与真实文件内容。
 */
@Documented
@Constraint(validatedBy = {FileUploadConstraintValidator.class, FileUploadListConstraintValidator.class})
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER, ElementType.ANNOTATION_TYPE,
        ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidFileUpload {

    /**
     * 定义文件校验不通过时的提示。
     * @return 校验失败消息模板
     */
    String message() default "上传文件不符合安全要求";

    /**
     * 指定哪些 Bean Validation 分组应用该约束。
     * @return 适用的校验分组
     */
    Class<?>[] groups() default {};

    /**
     * 向校验调用方传递约束的附加元数据。
     * @return 约束附加信息的类型
     */
    Class<? extends Payload>[] payload() default {};

    /**
     * 限制可接受的文件后缀。
     * @return 允许上传的文件扩展名
     */
    String[] extensions() default {"doc", "docx", "xls", "xlsx", "pdf"};

    /**
     * 限定可接受的 MIME 类型。
     * @return 允许上传的媒体类型
     */
    String[] mimeTypes() default {
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.ms-excel",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/pdf"
    };

    /**
     * 限制单个文件的体积。
     * @return 允许上传的最大字节数
     */
    long maxSizeBytes() default 10L * 1024L * 1024L;

    /**
     * 控制缺少上传文件时是否拒绝请求。
     * @return 是否必须提供文件
     */
    boolean required() default true;

    /**
     * 控制是否执行额外的严格校验。
     * @return 是否启用严格检查
     */
    boolean strict() default true;
}
