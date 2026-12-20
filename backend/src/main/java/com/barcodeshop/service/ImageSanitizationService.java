package com.barcodeshop.service;

import com.barcodeshop.config.AppSecurityProperties;
import com.barcodeshop.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Iterator;

/**
 * Hardened image sanitization pipeline for Base64 storage in PostgreSQL:
 * - Strips optional data-URI prefix strictly
 * - Enforces decoded byte limit (default 2 MB)
 * - Checks magic bytes (JPEG/PNG only for built-in ImageIO safety; rejects SVG/HTML/GIF/EXE polyglots)
 * - Checks width/height BEFORE full decode to prevent decompression bomb OOM DoS
 * - Re-encodes into clean RGB/ARGB BufferedImage (strips EXIF, scripts, trailing payloads)
 * - Generates resized full image + 320px thumbnail as Base64
 */
@Service
public class ImageSanitizationService {

    private final int maxDecodedBytes;
    private final int maxDimensionPx;
    private final int targetFullMaxPx;
    private final int targetThumbMaxPx;

    public ImageSanitizationService(AppSecurityProperties properties) {
        AppSecurityProperties.Image img = properties.getImage();
        this.maxDecodedBytes = img.getMaxDecodedBytes();
        this.maxDimensionPx = img.getMaxDimensionPx();
        this.targetFullMaxPx = img.getTargetFullMaxPx();
        this.targetThumbMaxPx = img.getTargetThumbMaxPx();
    }

    public SanitizedImage sanitize(String rawBase64Input) {
        if (rawBase64Input == null || rawBase64Input.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_IMAGE", "Image Base64 payload is required.");
        }

        String base64Payload = rawBase64Input.trim();
        int commaIdx = base64Payload.indexOf(',');
        if (base64Payload.startsWith("data:") && commaIdx > 0) {
            base64Payload = base64Payload.substring(commaIdx + 1).trim();
        }

        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(base64Payload);
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_IMAGE_BASE64", "Invalid Base64 image data.");
        }

        if (decoded.length == 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_IMAGE", "Image payload is empty.");
        }
        if (decoded.length > maxDecodedBytes) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "IMAGE_TOO_LARGE",
                    "Image exceeds maximum allowed size of " + maxDecodedBytes + " bytes.");
        }

        String format = detectAllowedMagicBytes(decoded);
        if (format == null) {
            throw new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_IMAGE_TYPE",
                    "Only valid JPEG and PNG images are permitted.");
        }

        try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(decoded))) {
            if (iis == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "CORRUPT_IMAGE", "Unable to parse image stream.");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            if (!readers.hasNext()) {
                throw new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_IMAGE_TYPE", "Unsupported image encoding.");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(iis, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || width > maxDimensionPx || height > maxDimensionPx) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_IMAGE_DIMENSIONS",
                            "Image dimensions must be between 1x1 and " + maxDimensionPx + "x" + maxDimensionPx + " px.");
                }

                BufferedImage source = reader.read(0);
                if (source == null) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "CORRUPT_IMAGE", "Decoded image is empty.");
                }

                boolean preserveAlpha = "png".equals(format);
                String outputFormat = preserveAlpha ? "png" : "jpeg";
                String mimeType = preserveAlpha ? "image/png" : "image/jpeg";

                BufferedImage fullImg = resizeAndCopy(source, targetFullMaxPx, preserveAlpha);
                BufferedImage thumbImg = resizeAndCopy(source, targetThumbMaxPx, preserveAlpha);

                byte[] fullBytes = encode(fullImg, outputFormat);
                byte[] thumbBytes = encode(thumbImg, outputFormat);

                if (fullBytes.length > maxDecodedBytes) {
                    throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "IMAGE_TOO_LARGE",
                            "Sanitized image exceeds maximum storage size.");
                }

                return new SanitizedImage(
                        mimeType,
                        fullBytes.length,
                        Base64.getEncoder().encodeToString(fullBytes),
                        Base64.getEncoder().encodeToString(thumbBytes)
                );
            } finally {
                reader.dispose();
            }
        } catch (ApiException e) {
            throw e;
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CORRUPT_IMAGE", "Failed to process uploaded image.");
        }
    }

    private static String detectAllowedMagicBytes(byte[] bytes) {
        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xFF
                && (bytes[1] & 0xFF) == 0xD8
                && (bytes[2] & 0xFF) == 0xFF) {
            return "jpeg";
        }
        if (bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89
                && bytes[1] == 0x50
                && bytes[2] == 0x4E
                && bytes[3] == 0x47
                && bytes[4] == 0x0D
                && bytes[5] == 0x0A
                && bytes[6] == 0x1A
                && bytes[7] == 0x0A) {
            return "png";
        }
        return null;
    }

    private static BufferedImage resizeAndCopy(BufferedImage src, int maxDim, boolean preserveAlpha) {
        int w = src.getWidth();
        int h = src.getHeight();
        double scale = Math.min(1.0, (double) maxDim / Math.max(w, h));
        int newW = Math.max(1, (int) Math.round(w * scale));
        int newH = Math.max(1, (int) Math.round(h * scale));

        int imageType = preserveAlpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
        BufferedImage clean = new BufferedImage(newW, newH, imageType);
        Graphics2D g = clean.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            if (!preserveAlpha) {
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, newW, newH);
            }
            g.drawImage(src, 0, 0, newW, newH, null);
        } finally {
            g.dispose();
        }
        return clean;
    }

    private static byte[] encode(BufferedImage img, String format) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        if (!ImageIO.write(img, format, baos)) {
            throw new IOException("No image writer found for format: " + format);
        }
        return baos.toByteArray();
    }

    public record SanitizedImage(
            String mimeType,
            int fileSizeBytes,
            String imageBase64,
            String thumbnailBase64
    ) {}
}
