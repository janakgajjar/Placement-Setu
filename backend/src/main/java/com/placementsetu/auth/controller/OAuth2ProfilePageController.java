package com.placementsetu.auth.controller;

import java.util.Objects;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.util.HtmlUtils;

/**
 * Serves a simple HTML landing page at /profile for the session-based
 * Google OAuth2 login flow.
 */
@Controller
public class OAuth2ProfilePageController {

    @GetMapping(value = "/profile", produces = MediaType.TEXT_HTML_VALUE)
    @ResponseBody
    public String profilePage(@AuthenticationPrincipal OAuth2User principal) {
        if (principal == null) {
            return """
                    <!DOCTYPE html>
                    <html lang="en">
                    <head><meta charset="UTF-8"><title>Google Login Required</title></head>
                    <body style="font-family: sans-serif; padding: 40px;">
                        <h2>Not Signed In</h2>
                        <p><a href="/oauth2/authorization/google">Sign in with Google</a></p>
                    </body>
                    </html>
                    """;
        }

        String name = HtmlUtils.htmlEscape(Objects.toString(principal.getAttributes().get("name"), ""));
        String email = HtmlUtils.htmlEscape(Objects.toString(principal.getAttributes().get("email"), ""));
        String sub = HtmlUtils.htmlEscape(Objects.toString(principal.getAttributes().get("sub"), ""));
        return """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                    <meta charset="UTF-8">
                    <title>PlacementSetu - Google OAuth2 Profile</title>
                </head>
                <body style="font-family: sans-serif; max-width: 600px; margin: 40px auto; padding: 24px; border: 1px solid #ddd; border-radius: 8px;">
                    <h2>Google OAuth2 Login Successful</h2>
                    <p><strong>Name:</strong> %s</p>
                    <p><strong>Email:</strong> %s</p>
                    <p><strong>Google Subject ID:</strong> <code>%s</code></p>
                    <p><a href="/api/v1/oauth2/me">View JSON Profile (/api/v1/oauth2/me)</a></p>
                    <form method="post" action="/oauth2/logout" style="margin-top: 20px;">
                        <button type="submit" style="padding: 8px 16px; cursor: pointer;">Logout OAuth2 Session</button>
                    </form>
                </body>
                </html>
                """
                .formatted(name, email, sub);
    }
}