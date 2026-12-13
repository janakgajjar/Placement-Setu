package com.placementsetu.auth.controller;

import com.placementsetu.common.ApiResponse;
import com.placementsetu.exception.UnauthorizedException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Exposes the currently authenticated Google OAuth2 user's profile
 * from the session-based OAuth2 flow (separate from stateless JWT auth).
 */
@Tag(name = "OAuth2 Profile", description = "Session-based Google OAuth2 user profile")
@RestController
@RequestMapping("/api/v1/oauth2")
public class OAuth2ProfileController {

    @Operation(summary = "Get current Google OAuth2 authenticated user profile")
    @GetMapping("/me")
    public ApiResponse<Map<String, Object>> getCurrentOAuth2User(
            @AuthenticationPrincipal OAuth2User principal) {

        if (principal == null) {
            throw new UnauthorizedException("No active Google OAuth2 session found.");
        }

        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("sub", principal.getAttribute("sub"));
        profile.put("name", principal.getAttribute("name"));
        profile.put("email", principal.getAttribute("email"));
        profile.put("picture", principal.getAttribute("picture"));
        profile.put("emailVerified", principal.getAttribute("email_verified"));

        return ApiResponse.success("OAuth2 user profile fetched successfully", profile);
    }
}