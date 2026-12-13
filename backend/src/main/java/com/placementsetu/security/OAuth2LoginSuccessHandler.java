package com.placementsetu.security;

import com.placementsetu.common.enums.AccountStatus;
import com.placementsetu.user.entity.User;
import com.placementsetu.user.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * Bridges Google OAuth2 login to the PlacementSetu React portal by verifying
 * the Google email belongs to an ACTIVE PlacementSetu user and redirecting
 * to the frontend callback with short-lived JWT tokens in the URL fragment.
 */
@Component
@RequiredArgsConstructor
public class OAuth2LoginSuccessHandler implements AuthenticationSuccessHandler {

    private final UserRepository userRepository;
    private final JwtService jwtService;

    @Value("${app.mail.app-base-url:http://localhost:5173}")
    private String frontendBaseUrl;

    @Override
    public void onAuthenticationSuccess(
            HttpServletRequest request,
            HttpServletResponse response,
            Authentication authentication) throws IOException {

        OAuth2User oauth2User = (OAuth2User) authentication.getPrincipal();
        String email = Objects.toString(oauth2User.getAttributes().get("email"), "").trim();
        Object verifiedAttr = oauth2User.getAttributes().get("email_verified");
        boolean emailVerified = Boolean.TRUE.equals(verifiedAttr)
                || "true".equalsIgnoreCase(String.valueOf(verifiedAttr));

        if (email.isEmpty() || !emailVerified) {
            response.sendRedirect(frontendBaseUrl + "/login?error=oauth2_unverified");
            return;
        }

        User user = userRepository.findByEmailIgnoreCase(email).orElse(null);
        if (user == null) {
            response.sendRedirect(frontendBaseUrl + "/login?error=oauth2_unregistered");
            return;
        }
        if (user.getAccountStatus() != AccountStatus.ACTIVE) {
            response.sendRedirect(frontendBaseUrl + "/login?error=oauth2_inactive");
            return;
        }

        String accessToken = jwtService.generateAccessToken(user.getId(), user.getEmail(), user.getRole());
        String refreshToken = jwtService.generateRefreshToken(user.getId());

        String fragment = "accessToken=" + URLEncoder.encode(accessToken, StandardCharsets.UTF_8)
                + "&refreshToken=" + URLEncoder.encode(refreshToken, StandardCharsets.UTF_8);

        response.sendRedirect(frontendBaseUrl + "/oauth2/callback#" + fragment);
    }
}