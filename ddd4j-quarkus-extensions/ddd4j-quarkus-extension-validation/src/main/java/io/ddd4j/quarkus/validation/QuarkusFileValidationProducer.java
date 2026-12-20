package io.ddd4j.quarkus.validation;

import io.ddd4j.extension.validation.DefaultValidatableFile;
import io.ddd4j.extension.validation.DetectedFileType;
import io.ddd4j.extension.validation.FileContentCheckProvider;
import io.ddd4j.extension.validation.FileValidationService;
import io.ddd4j.extension.validation.OfficeFileTypeDetector;
import io.github.easy4j.validation.file.TikaFileTypeDetector;
import io.github.easy4j.validation.provider.FileContentCheckStrategy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

import java.util.List;

/**
 * 提供框架无关文件校验服务的 CDI Bean。
 */
@ApplicationScoped
public class QuarkusFileValidationProducer {

    /** 供容器实例化 QuarkusFileValidationProducer。 */
    public QuarkusFileValidationProducer() {
    }

    /**
     * 文件校验服务。
     * @param providers  参数
     * @return 文件校验服务
     */
    @Produces
    @Singleton
    public FileValidationService fileValidationService(Instance<FileContentCheckProvider> providers) {
        List<FileContentCheckProvider> contentCheckProviders = providers.stream().toList();
        return new FileValidationService(new OfficeFileTypeDetector(), contentCheckProviders);
    }

    /**
     * 将按扩展名选择的 Easy4J 检查器和原有的应用检查器串联。
     * 同一扩展名可以匹配多个旧检查器，任意一个拒绝都必须阻止上传。
     */
    @Produces
    @Singleton
    io.github.easy4j.validation.file.FileValidationService easy4jFileValidationService(
            Instance<io.github.easy4j.validation.provider.FileContentCheckProvider> providers,
            Instance<FileContentCheckProvider> legacyProviders) {
        FileContentCheckStrategy strategy = new FileContentCheckStrategy(providers.stream().toList());
        List<FileContentCheckProvider> checks = legacyProviders.stream().toList();
        return new io.github.easy4j.validation.file.FileValidationService(new TikaFileTypeDetector(), strategy,
                (file, type) -> {
                    if (checks.isEmpty()) {
                        return true;
                    }
                    DetectedFileType detected = new DetectedFileType(type.getExtension(), type.getMimeType());
                    DefaultValidatableFile upload = new DefaultValidatableFile(file.getOriginalFilename(),
                            file.getContentType(), file.getSize(), file::getInputStream);
                    for (FileContentCheckProvider check : checks) {
                        if (check.supports(detected.extension()) && !check.check(upload, detected)) {
                            return false;
                        }
                    }
                    return true;
                });
    }
}
