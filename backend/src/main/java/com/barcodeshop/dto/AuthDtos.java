package com.barcodeshop.dto;

import com.barcodeshop.domain.enums.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public final class AuthDtos {
    private AuthDtos() {}

    public record RegisterRequest(
            @NotBlank @Size(min = 2, max = 120) String fullName,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 12, max = 128) String password
    ) {}

    public record LoginRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 1, max = 128) String password
    ) {}

    public record RefreshRequest(
            @NotBlank @Size(max = 256) String refreshToken
    ) {}

    public record LogoutRequest(
            @Size(max = 256) String refreshToken
    ) {}

    public record UserProfileResponse(
            UUID id,
            String fullName,
            String email,
            Role role
    ) {}

    public record TokenResponse(
            String accessToken,
            String refreshToken,
            String tokenType,
            long expiresInSeconds,
            UserProfileResponse user
    ) {}
}
