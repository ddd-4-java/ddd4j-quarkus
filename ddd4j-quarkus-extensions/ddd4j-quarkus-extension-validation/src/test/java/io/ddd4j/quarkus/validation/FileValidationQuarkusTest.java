package io.ddd4j.quarkus.validation;

import io.ddd4j.extension.validation.DetectedFileType;
import io.ddd4j.extension.validation.FileValidationService;
import io.ddd4j.extension.validation.ValidatableFile;
import io.github.easy4j.validation.file.UploadFile;
import io.github.easy4j.validation.provider.FileContentCheckProvider;
import io.quarkus.test.junit.QuarkusTest;
import io.github.easy4j.validation.file.FileValidationPolicy;
import org.jboss.resteasy.reactive.multipart.FileUpload;
import org.junit.jupiter.api.io.TempDir;
import jakarta.ws.rs.core.MultivaluedMap;
import jakarta.ws.rs.core.MultivaluedHashMap;
import java.nio.file.Path;
import java.nio.file.Files;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Quarkus 文件上传约束集成测试。
 */
@QuarkusTest
class FileValidationQuarkusTest {

    @Inject
    FileValidationService validationService;

    @Inject
    io.github.easy4j.validation.file.FileValidationService easy4jValidationService;

    @Test
    void shouldProvideCoreValidationServiceThroughCdi() {
        assertNotNull(validationService);
        assertNotNull(easy4jValidationService);
    }

    @Test
    void shouldAcceptPdfWithMatchingHeader() {
        given()
                .multiPart("file", "report.pdf", pdfBytes(), "application/pdf")
                .when().post("/validation/files")
                .then().statusCode(200);
    }

    @Test
    void shouldRejectExecutableRenamedAsPdf() {
        byte[] executable = "MZ\u0090\u0000malicious".getBytes(StandardCharsets.ISO_8859_1);
        given()
                .multiPart("file", "report.pdf", executable, "application/pdf")
                .when().post("/validation/files")
                .then().statusCode(400);
    }

    @Test
    void shouldRejectPdfBlockedByEasy4jProvider() {
        given()
                .multiPart("file", "blocked.pdf", pdfBytes(), "application/pdf")
                .when().post("/validation/files")
                .then().statusCode(400);
    }

    @Test
    void shouldStillRejectPdfBlockedByLegacyProvider() {
        given()
                .multiPart("file", "legacy-blocked.pdf", pdfBytes(), "application/pdf")
                .when().post("/validation/files")
                .then().statusCode(400);
    }

    @Inject
    QuarkusFileValidator validator;

    @Test
    void programmaticPolicyChecksContentAndProviders(@TempDir Path directory) throws Exception {
        Path path = Files.write(directory.resolve("upload"), pdfBytes());
        FileValidationPolicy policy = FileValidationPolicy.builder().required(true).strict(true)
                .maxSizeBytes(1024L).allowedExtensions(new String[]{"pdf"})
                .allowedMimeTypes(new String[]{"application/pdf"}).build();
        FileUpload file = upload(path, "report.pdf");
        assertThrows(NullPointerException.class, () -> validator.validateUpload(file, null));
        assertFalse(validator.validateUpload(null, policy).isValid());
        assertTrue(validator.validateUpload(file, policy).isValid());
        assertFalse(validator.validateUpload(upload(path, "blocked.pdf"), policy).isValid());
        FileUpload legacyBlocked = upload(path, "legacy-blocked.pdf");
        assertFalse(validator.validateUpload(legacyBlocked, policy).isValid());
        io.ddd4j.extension.validation.FileValidationPolicy legacy =
                io.ddd4j.extension.validation.FileValidationPolicy.builder().required(true).strict(true)
                        .maxSizeBytes(1024L).allowedExtensions("pdf").allowedMimeTypes("application/pdf").build();
        assertTrue(validator.validate(file, legacy).valid());
        assertFalse(validator.validate(legacyBlocked, legacy).valid());
        Files.writeString(path, "MZ executable");
        assertFalse(validator.validateUpload(file, policy).isValid());
    }

    private FileUpload upload(Path path, String name) {
        return new FileUpload() {
            @Override public String name() { return "file"; }
            @Override public String fileName() { return name; }
            @Override public Path filePath() { return path; }
            @Override public long size() { return path.toFile().length(); }
            @Override public String contentType() { return "application/pdf"; }
            @Override public String charSet() { return "UTF-8"; }
            @Override public MultivaluedMap<String, String> getHeaders() { return new MultivaluedHashMap<>(); }
        };
    }

    @Singleton
    static class PdfRule implements FileContentCheckProvider {
        @Override
        public Boolean check(UploadFile file) {
            return !"blocked.pdf".equals(file.getOriginalFilename());
        }

        @Override
        public String support() {
            return "pdf";
        }
    }

    @Singleton
    static class LegacyPdfRule implements io.ddd4j.extension.validation.FileContentCheckProvider {
        @Override
        public boolean supports(String extension) {
            return "pdf".equals(extension);
        }

        @Override
        public boolean check(ValidatableFile file, DetectedFileType type) {
            return !"legacy-blocked.pdf".equals(file.fileName());
        }
    }

    private byte[] pdfBytes() {
        return "%PDF-1.7\n1 0 obj\n<<>>\nendobj\n%%EOF".getBytes(StandardCharsets.US_ASCII);
    }
}
