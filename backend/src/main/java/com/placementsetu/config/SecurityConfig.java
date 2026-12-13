package com.placementsetu.config;

import com.placementsetu.security.OAuth2LoginSuccessHandler;
import com.placementsetu.security.JwtAuthenticationEntryPoint;
import com.placementsetu.security.JwtFilter;
import com.placementsetu.security.RateLimitingFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfigurationSource;

/**
 * Dual security filter chain configuration:
 * - @Order(0): Session-based Google OAuth2 flow (/oauth2/**, /login/**,
 * /profile, /api/v1/oauth2/**)
 * - @Order(1): Stateless JWT REST API flow (all other endpoints, including
 * /api/v1/**)
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

        private final JwtFilter jwtFilter;
        private final RateLimitingFilter rateLimitingFilter;
        private final JwtAuthenticationEntryPoint authenticationEntryPoint;
        private final CorsConfigurationSource corsConfigurationSource;
        private final OAuth2LoginSuccessHandler oauth2LoginSuccessHandler;

        private static final String[] PUBLIC_ENDPOINTS = {
                        "/api/v1/auth/**",
                        "/api/v1/public/**",
                        "/actuator/health",
                        "/health",
                        "/api/v1/health"
        };

        private static final String[] ADMIN_ONLY_ENDPOINTS = {
                        "/actuator/**",
                        "/v3/api-docs/**",
                        "/swagger-ui/**",
                        "/swagger-ui.html"
        };

        @Bean
        @Order(0)
        public SecurityFilterChain oauth2FilterChain(HttpSecurity http) throws Exception {
                http
                                .securityMatcher("/oauth2/**", "/login/**", "/profile", "/api/v1/oauth2/**")
                                .csrf(csrf -> csrf.ignoringRequestMatchers("/oauth2/logout"))
                                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                                .authorizeHttpRequests(auth -> auth
                                                .requestMatchers("/oauth2/**", "/login/**").permitAll()
                                                .anyRequest().authenticated())
                                .oauth2Login(oauth2 -> oauth2
                                                .successHandler(oauth2LoginSuccessHandler))
                                .logout(logout -> logout
                                                .logoutUrl("/oauth2/logout")
                                                .logoutSuccessUrl("/profile")
                                                .invalidateHttpSession(true)
                                                .deleteCookies("JSESSIONID"));

                return http.build();
        }

        @Bean
        @Order(1)
        public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
                http
                                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                                .csrf(csrf -> csrf.disable())
                                .headers(headers -> headers
                                                .frameOptions(frame -> frame.deny())
                                                .contentTypeOptions(org.springframework.security.config.Customizer
                                                                .withDefaults())
                                                .httpStrictTransportSecurity(hsts -> hsts
                                                                .includeSubDomains(true)
                                                                .maxAgeInSeconds(31536000))
                                                .referrerPolicy(ref -> ref.policy(
                                                                org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN)))
                                .exceptionHandling(ex -> ex.authenticationEntryPoint(authenticationEntryPoint))
                                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                                .authorizeHttpRequests(auth -> auth
                                                .requestMatchers(PUBLIC_ENDPOINTS).permitAll()
                                                .requestMatchers(ADMIN_ONLY_ENDPOINTS).hasRole("ADMIN")
                                                .anyRequest().authenticated())
                                .addFilterBefore(rateLimitingFilter, UsernamePasswordAuthenticationFilter.class)
                                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);

                return http.build();
        }

        @Bean
        public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
                return config.getAuthenticationManager();
        }
}