package com.placementsetu.config;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.Ordered;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Early startup validator for mandatory application secrets.
 *
 * Implements BeanFactoryPostProcessor + Ordered.HIGHEST_PRECEDENCE so that
 * validation executes after Environment loading but BEFORE any singleton bean
 * (including HikariDataSource, EntityManagerFactory, or JwtService) is created.
 *
 * Security note: Never include secret values in exception messages or logs.
 */
@Component
public class RequiredSecretsValidator implements BeanFactoryPostProcessor, EnvironmentAware, Ordered {

    public static final int MIN_JWT_SECRET_BYTES = 32;

    private static final Set<String> KNOWN_PLACEHOLDERS = Set.of(
            "changeme",
            "change-me",
            "change_me",
            "secret",
            "default-secret",
            "jwt-secret",
            "your-secret-key",
            "your-256-bit-secret",
            "replace-with-secure-secret",
            "replace-me"
    );

    private Environment environment;

    @Override
    public void setEnvironment(Environment environment) {
        this.environment = environment;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) throws BeansException {
        validate(this.environment);
    }

    /**
     * Validates all required secrets from the given Spring Environment.
     * Exposed package/publicly for isolated unit testing with MockEnvironment.
     */
    public void validate(Environment env) {
        if (env == null) {
            throw new IllegalStateException("Spring Environment is not initialized; cannot validate required secrets.");
        }

        validateDbPassword(env.getProperty("spring.datasource.password"));
        validateJwtSecret(env.getProperty("app.jwt.secret"));
    }

    public static void validateDbPassword(String dbPassword) {
        if (dbPassword == null || dbPassword.isBlank()) {
            throw new IllegalStateException(
                    "Missing or blank required configuration: 'spring.datasource.password' (DB_PASSWORD). " +
                    "Refusing to start before attempting any database connection."
            );
        }
        if (isUnresolvedPlaceholder(dbPassword)) {
            throw new IllegalStateException(
                    "Unresolved placeholder in 'spring.datasource.password'. Set DB_PASSWORD in your environment."
            );
        }
    }

    public static void validateJwtSecret(String jwtSecret) {
        if (jwtSecret == null || jwtSecret.isBlank()) {
            throw new IllegalStateException(
                    "Missing or blank required configuration: 'app.jwt.secret' (JWT_SECRET). " +
                    "Refusing to start without a cryptographically strong signing key."
            );
        }
        if (isUnresolvedPlaceholder(jwtSecret)) {
            throw new IllegalStateException(
                    "Unresolved placeholder in 'app.jwt.secret'. Set JWT_SECRET in your environment."
            );
        }

        String normalized = jwtSecret.trim().toLowerCase(Locale.ROOT);
        if (KNOWN_PLACEHOLDERS.contains(normalized) || containsPlaceholderMarker(normalized)) {
            throw new IllegalStateException(
                    "Insecure placeholder value detected for 'app.jwt.secret'. " +
                    "Provide a cryptographically random secret of at least " + MIN_JWT_SECRET_BYTES + " bytes."
            );
        }

        // JwtService uses raw UTF-8 bytes: secret.getBytes(StandardCharsets.UTF_8)
        int byteLength = jwtSecret.getBytes(StandardCharsets.UTF_8).length;
        if (byteLength < MIN_JWT_SECRET_BYTES) {
            throw new IllegalStateException(
                    "Weak 'app.jwt.secret': HS256 requires at least " + MIN_JWT_SECRET_BYTES +
                    " bytes (256 bits) of key material."
            );
        }
    }

    private static boolean isUnresolvedPlaceholder(String value) {
        return value.contains("${") && value.contains("}");
    }

    private static boolean containsPlaceholderMarker(String normalized) {
        for (String marker : List.of("changeme", "change-me", "change_me", "replace-with", "replace_me", "your-secret")) {
            if (normalized.contains(marker)) {
                return true;
            }
        }
        return false;
    }
}
