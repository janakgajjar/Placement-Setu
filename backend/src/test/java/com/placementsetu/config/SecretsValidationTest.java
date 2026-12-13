package com.placementsetu.config;

import com.placementsetu.common.enums.UserRole;
import com.placementsetu.security.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Isolated unit tests for H-01 secret validation.
 * Uses MockEnvironment and dummy non-production values; never connects to
 * PostgreSQL.
 */
class SecretsValidationTest {

        private static final String DUMMY_VALID_DB_PASSWORD = "unit-test-only-db-password";
        private static final String DUMMY_VALID_JWT_SECRET = "unit-test-only-32-byte-jwt-signing-key-12345";

        private final RequiredSecretsValidator validator = new RequiredSecretsValidator();

        @Test
        void missingDbPassword_failsSafely() {
                MockEnvironment env = new MockEnvironment()
                                .withProperty("app.jwt.secret", DUMMY_VALID_JWT_SECRET);

                assertThatThrownBy(() -> validator.validate(env))
                                .isInstanceOf(IllegalStateException.class)
                                .hasMessageContaining("spring.datasource.password");
        }

        @Test
        void blankDbPassword_failsSafely() {
                MockEnvironment env = new MockEnvironment()
                                .withProperty("spring.datasource.password", "   ")
                                .withProperty("app.jwt.secret", DUMMY_VALID_JWT_SECRET);

                assertThatThrownBy(() -> validator.validate(env))
                                .isInstanceOf(IllegalStateException.class)
                                .hasMessageContaining("spring.datasource.password");
        }

        @Test
        void missingJwtSecret_failsSafely() {
                MockEnvironment env = new MockEnvironment()
                                .withProperty("spring.datasource.password", DUMMY_VALID_DB_PASSWORD);

                assertThatThrownBy(() -> validator.validate(env))
                                .isInstanceOf(IllegalStateException.class)
                                .hasMessageContaining("app.jwt.secret");
        }

        @Test
        void blankJwtSecret_failsSafely() {
                MockEnvironment env = new MockEnvironment()
                                .withProperty("spring.datasource.password", DUMMY_VALID_DB_PASSWORD)
                                .withProperty("app.jwt.secret", "   ");

                assertThatThrownBy(() -> validator.validate(env))
                                .isInstanceOf(IllegalStateException.class)
                                .hasMessageContaining("app.jwt.secret");
        }

        @Test
        void weakJwtSecret_failsSafelyWithoutLeakingSecret() {
                String weakSecret = "short-weak-secret";
                MockEnvironment env = new MockEnvironment()
                                .withProperty("spring.datasource.password", DUMMY_VALID_DB_PASSWORD)
                                .withProperty("app.jwt.secret", weakSecret);

                assertThatThrownBy(() -> validator.validate(env))
                                .isInstanceOf(IllegalStateException.class)
                                .hasMessageContaining("app.jwt.secret")
                                .hasMessageNotContaining(weakSecret);
        }

        @Test
        void placeholderJwtSecret_failsSafely() {
                MockEnvironment env = new MockEnvironment()
                                .withProperty("spring.datasource.password", DUMMY_VALID_DB_PASSWORD)
                                .withProperty("app.jwt.secret", "CHANGE_ME_LOCAL_DEV_ONLY_MIN_32_CHARACTERS_LONG");

                assertThatThrownBy(() -> validator.validate(env))
                                .isInstanceOf(IllegalStateException.class)
                                .hasMessageContaining("placeholder");
        }

        @Test
        void validJwtSecret_worksWithJwtService() {
                JwtService jwtService = new JwtService(DUMMY_VALID_JWT_SECRET, 15L, 7L);
                UUID userId = UUID.randomUUID();

                String accessToken = jwtService.generateAccessToken(userId, "student@vidyapith.edu", UserRole.STUDENT);
                String refreshToken = jwtService.generateRefreshToken(userId);

                assertThat(jwtService.isTokenValid(accessToken)).isTrue();
                assertThat(jwtService.isRefreshToken(refreshToken)).isTrue();
                assertThat(jwtService.extractUserId(accessToken)).isEqualTo(userId);
        }

    @Test
    void validConfiguration_passesValidation() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("spring.datasource.password", DUMMY_VALID_DB_PASSWORD)
                .withProperty("app.jwt.secret", DUMMY_VALID_JWT_SECRET);

        assertThatCode(() -> validator.validate(env)).doesNotThrowAnyException();
    }
}
