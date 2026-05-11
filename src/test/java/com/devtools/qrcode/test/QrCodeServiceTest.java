package com.devtools.qrcode.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.qrcode.QrCodeErrorLevel;
import com.devtools.qrcode.QrCodeException;
import com.devtools.qrcode.QrCodeRequest;
import com.devtools.qrcode.QrCodeResult;
import com.devtools.qrcode.QrCodeService;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.awt.image.BufferedImage;

class QrCodeServiceTest {

    private QrCodeService service;

    @BeforeEach
    void setUp() {
        service = new QrCodeService();
    }

    @Test
    void testGenerateSuccess() throws IOException {
        String content = "https://example.com/ticket?code=TICKET-001";
        QrCodeRequest request = QrCodeRequest.of(content, QrCodeErrorLevel.M, 2, 6);
        QrCodeResult result = service.generate(request);

        assertNotNull(result);
        assertNotNull(result.imageBytes());
        assertTrue(result.imageBytes().length > 0);
        assertEquals("image/png", result.mimeType());
        assertEquals(QrCodeErrorLevel.M, result.errorLevel());
        assertEquals(2, result.margin());
        assertEquals(6, result.moduleSize());
        assertTrue(result.pixelWidth() > 0);
        assertEquals(result.pixelWidth(), result.pixelHeight());
        assertNotNull(result.contentDigest());
        assertEquals(64, result.contentDigest().length());
        assertEquals(result.imageBytes().length, result.outputBytes());

        ByteArrayInputStream bais = new ByteArrayInputStream(result.imageBytes());
        BufferedImage image = ImageIO.read(bais);
        assertNotNull(image);
        assertEquals(result.pixelWidth(), image.getWidth());
        assertEquals(result.pixelHeight(), image.getHeight());
    }

    @Test
    void testGenerateNullContent() {
        QrCodeRequest request = QrCodeRequest.of(null);
        QrCodeException e = assertThrows(QrCodeException.class, () -> service.generate(request));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testGenerateOptionConflict() {
        QrCodeRequest request = new QrCodeRequest(
                "https://example.com",
                QrCodeErrorLevel.M,
                2,
                6,
                50,
                "PNG"
        );
        QrCodeException e = assertThrows(QrCodeException.class, () -> service.generate(request));
        assertEquals("OPTION_CONFLICT", e.getErrorCode());
        assertTrue(e.getMessage().contains("moduleSize and nominalSizeMm"));
    }

    @Test
    void testGenerateInvalidMargin() {
        QrCodeRequest request = QrCodeRequest.of("test", QrCodeErrorLevel.M, 100, 6);
        QrCodeException e = assertThrows(QrCodeException.class, () -> service.generate(request));
        assertEquals("INVALID_MARGIN", e.getErrorCode());
    }

    @Test
    void testGenerateInvalidModuleSize() {
        QrCodeRequest request = QrCodeRequest.of("test", QrCodeErrorLevel.M, 2, 100);
        QrCodeException e = assertThrows(QrCodeException.class, () -> service.generate(request));
        assertEquals("INVALID_MODULE_SIZE", e.getErrorCode());
    }

    @Test
    void testGenerateInvalidFormat() {
        QrCodeRequest request = new QrCodeRequest(
                "test",
                QrCodeErrorLevel.M,
                2,
                6,
                null,
                "GIF"
        );
        QrCodeException e = assertThrows(QrCodeException.class, () -> service.generate(request));
        assertEquals("INVALID_FORMAT", e.getErrorCode());
    }

    @Test
    void testGenerateWithJpegFormat() throws IOException {
        QrCodeRequest request = new QrCodeRequest(
                "https://example.com",
                QrCodeErrorLevel.Q,
                4,
                8,
                null,
                "JPEG"
        );
        QrCodeResult result = service.generate(request);
        assertNotNull(result);
        assertEquals("image/jpeg", result.mimeType());
        assertTrue(result.imageBytes().length > 0);

        ByteArrayInputStream bais = new ByteArrayInputStream(result.imageBytes());
        BufferedImage image = ImageIO.read(bais);
        assertNotNull(image);
    }

    @Test
    void testErrorLevelEnum() {
        assertEquals(7, QrCodeErrorLevel.L.percent());
        assertEquals(15, QrCodeErrorLevel.M.percent());
        assertEquals(25, QrCodeErrorLevel.Q.percent());
        assertEquals(30, QrCodeErrorLevel.H.percent());

        assertEquals(QrCodeErrorLevel.L, QrCodeErrorLevel.fromName("L"));
        assertEquals(QrCodeErrorLevel.M, QrCodeErrorLevel.fromName("m"));
        assertEquals(QrCodeErrorLevel.Q, QrCodeErrorLevel.fromName(" Q "));
        assertEquals(QrCodeErrorLevel.M, QrCodeErrorLevel.fromName(null));

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> QrCodeErrorLevel.fromName("INVALID"));
        assertTrue(e.getMessage().contains("Unknown error level"));
    }

    @Test
    void testGenerateEmptyContent() {
        QrCodeRequest request = QrCodeRequest.of("");
        QrCodeException e = assertThrows(QrCodeException.class, () -> service.generate(request));
        assertEquals("CONTENT_TOO_SHORT", e.getErrorCode());
    }

    @Test
    void testGenerateNullRequest() {
        QrCodeException e = assertThrows(QrCodeException.class, () -> service.generate(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testGenerateWithNominalSize() {
        QrCodeRequest request = new QrCodeRequest(
                "https://example.com/nominal",
                QrCodeErrorLevel.H,
                4,
                null,
                50,
                "PNG"
        );
        QrCodeResult result = service.generate(request);
        assertNotNull(result);
        assertTrue(result.imageBytes().length > 0);
        assertEquals(QrCodeErrorLevel.H, result.errorLevel());
        assertEquals(4, result.margin());
        assertTrue(result.moduleSize() > 0);
    }

    @Test
    void testGenerateInvalidNominalSizeTooSmall() {
        QrCodeRequest request = new QrCodeRequest(
                "test",
                QrCodeErrorLevel.M,
                2,
                null,
                5,
                "PNG"
        );
        QrCodeException e = assertThrows(QrCodeException.class, () -> service.generate(request));
        assertEquals("INVALID_NOMINAL_SIZE", e.getErrorCode());
    }

    @Test
    void testGenerateInvalidNominalSizeTooLarge() {
        QrCodeRequest request = new QrCodeRequest(
                "test",
                QrCodeErrorLevel.M,
                2,
                null,
                500,
                "PNG"
        );
        QrCodeException e = assertThrows(QrCodeException.class, () -> service.generate(request));
        assertEquals("INVALID_NOMINAL_SIZE", e.getErrorCode());
    }

    @Test
    void testGenerateNegativeMargin() {
        QrCodeRequest request = QrCodeRequest.of("test", QrCodeErrorLevel.M, -1, 6);
        QrCodeException e = assertThrows(QrCodeException.class, () -> service.generate(request));
        assertEquals("INVALID_MARGIN", e.getErrorCode());
    }

    @Test
    void testGenerateZeroModuleSize() {
        QrCodeRequest request = QrCodeRequest.of("test", QrCodeErrorLevel.M, 2, 0);
        QrCodeException e = assertThrows(QrCodeException.class, () -> service.generate(request));
        assertEquals("INVALID_MODULE_SIZE", e.getErrorCode());
    }

    @Test
    void testGenerateAllErrorLevels() {
        for (QrCodeErrorLevel level : QrCodeErrorLevel.values()) {
            QrCodeRequest request = QrCodeRequest.of("level:" + level.name(), level, 2, 4);
            QrCodeResult result = service.generate(request);
            assertNotNull(result);
            assertEquals(level, result.errorLevel());
            assertTrue(result.imageBytes().length > 0);
        }
    }

    @Test
    void testGenerateWithJpgFormatAlias() {
        QrCodeRequest request = new QrCodeRequest(
                "jpg-alias-test",
                QrCodeErrorLevel.M,
                2,
                6,
                null,
                "jpg"
        );
        QrCodeResult result = service.generate(request);
        assertNotNull(result);
        assertEquals("image/jpeg", result.mimeType());
    }

    @Test
    void testGenerateDefaults() {
        QrCodeRequest request = QrCodeRequest.of("default-options");
        QrCodeResult result = service.generate(request);
        assertNotNull(result);
        assertEquals(QrCodeErrorLevel.M, result.errorLevel());
        assertEquals(2, result.margin());
        assertEquals(6, result.moduleSize());
        assertEquals("image/png", result.mimeType());
    }

    @Test
    void testGenerateContentTooLong() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 2500; i++) {
            sb.append('x');
        }
        QrCodeRequest request = QrCodeRequest.of(sb.toString());
        QrCodeException e = assertThrows(QrCodeException.class, () -> service.generate(request));
        assertEquals("CONTENT_TOO_LONG", e.getErrorCode());
    }
}
