package io.ddd4j.quarkus.validation;

import io.github.easy4j.validation.provider.FileContentCheckProvider;
import io.github.easy4j.validation.provider.FileContentCheckStrategy;
import io.github.easy4j.validation.file.FileValidationService;
import io.github.easy4j.validation.file.TikaFileTypeDetector;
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

    /**
     * 无参构造函数。
     */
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
        return new FileValidationService(new TikaFileTypeDetector(), new FileContentCheckStrategy(contentCheckProviders), (file, type) -> true);
    }
}
