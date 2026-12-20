package io.ddd4j.quarkus.validation;

import io.github.easy4j.validation.file.FileValidationService;
import io.github.easy4j.validation.file.UploadFile;
import io.github.easy4j.validation.provider.FileContentCheckProvider;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Quarkus 文件上传约束集成测试。
 */
@QuarkusTest
class FileValidationQuarkusTest {

    @Inject
    FileValidationService validationService;

    @Test
    void shouldProvideCoreValidationServiceThroughCdi() {
        assertNotNull(validationService);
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

    private byte[] pdfBytes() {
        return "%PDF-1.7\n1 0 obj\n<<>>\nendobj\n%%EOF".getBytes(StandardCharsets.US_ASCII);
    }
}
