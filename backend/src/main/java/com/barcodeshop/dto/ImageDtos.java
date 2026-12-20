package com.barcodeshop.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public final class ImageDtos {
    private ImageDtos() {}

    public record ImageUploadRequest(
            @NotBlank @Size(max = 4_000_000) String imageBase64,
            boolean primary,
            @Min(0) Integer sortOrder,
            @Size(max = 255) String altText
    ) {}

    public record ImageUpdateRequest(
            Boolean primary,
            @Min(0) Integer sortOrder,
            @Size(max = 255) String altText
    ) {}

    public record ImageResponse(
            UUID id,
            UUID productId,
            String mimeType,
            int fileSizeBytes,
            boolean primary,
            int sortOrder,
            String altText,
            String imageBase64,
            String thumbnailBase64
    ) {}

    public record PrimaryImageSummary(
            UUID id,
            String mimeType,
            String thumbnailBase64
    ) {}
}
