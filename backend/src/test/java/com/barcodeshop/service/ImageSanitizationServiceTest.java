package com.barcodeshop.service;

import com.barcodeshop.config.AppSecurityProperties;
import com.barcodeshop.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class ImageSanitizationServiceTest {

    private final ImageSanitizationService svc = new ImageSanitizationService(new AppSecurityProperties());

    @Test
    void sanitizesValidPngAndGeneratesThumbnail() throws Exception {
        BufferedImage img = new BufferedImage(600, 400, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.BLUE);
        g.fillRect(0, 0, 600, 400);
        g.dispose();

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(img, "png", baos);
        String dataUri = "data:image/png;base64," + Base64.getEncoder().encodeToString(baos.toByteArray());

        ImageSanitizationService.SanitizedImage clean = svc.sanitize(dataUri);
        assertEquals("image/png", clean.mimeType());
        assertTrue(clean.fileSizeBytes() > 0);
        assertNotNull(clean.imageBase64());
        assertNotNull(clean.thumbnailBase64());
        assertTrue(clean.thumbnailBase64().length() <= clean.imageBase64().length());
    }

    @Test
    void rejectsSvgScriptPayload() {
        String fakeSvg = Base64.getEncoder().encodeToString(
                "<svg><script>alert(1)</script></svg>".getBytes(StandardCharsets.UTF_8));
        ApiException ex = assertThrows(ApiException.class, () -> svc.sanitize(fakeSvg));
        assertEquals(HttpStatus.UNSUPPORTED_MEDIA_TYPE, ex.getStatus());
    }

    @Test
    void rejectsOversizedPayload() {
        byte[] huge = new byte[2 * 1024 * 1024 + 10];
        String b64 = Base64.getEncoder().encodeToString(huge);
        ApiException ex = assertThrows(ApiException.class, () -> svc.sanitize(b64));
        assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, ex.getStatus());
    }
}
