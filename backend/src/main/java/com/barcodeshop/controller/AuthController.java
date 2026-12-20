package com.barcodeshop.controller;

import com.barcodeshop.dto.AuthDtos;
import com.barcodeshop.security.jwt.AuthUserPrincipal;
import com.barcodeshop.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthDtos.TokenResponse> register(@Valid @RequestBody AuthDtos.RegisterRequest request,
                                                           HttpServletRequest httpReq) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(authService.registerClient(request, httpReq.getRemoteAddr()));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthDtos.TokenResponse> login(@Valid @RequestBody AuthDtos.LoginRequest request,
                                                        HttpServletRequest httpReq) {
        return ResponseEntity.ok(authService.login(request, httpReq.getRemoteAddr()));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthDtos.TokenResponse> refresh(@Valid @RequestBody AuthDtos.RefreshRequest request,
                                                          HttpServletRequest httpReq) {
        return ResponseEntity.ok(authService.refresh(request, httpReq.getRemoteAddr()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, Object>> logout(@AuthenticationPrincipal AuthUserPrincipal principal,
                                                      @Valid @RequestBody(required = false) AuthDtos.LogoutRequest request,
                                                      HttpServletRequest httpReq) {
        authService.logout(principal.userId(), request, httpReq.getRemoteAddr());
        return ResponseEntity.ok(Map.of("loggedOut", true));
    }

    @GetMapping("/me")
    public ResponseEntity<AuthDtos.UserProfileResponse> me(@AuthenticationPrincipal AuthUserPrincipal principal) {
        return ResponseEntity.ok(authService.getProfile(principal.userId()));
    }
}
