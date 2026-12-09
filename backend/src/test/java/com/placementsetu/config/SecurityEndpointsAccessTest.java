package com.placementsetu.config;

import com.placementsetu.security.JwtAuthenticationEntryPoint;
import com.placementsetu.security.JwtFilter;
import com.placementsetu.security.OAuth2LoginSuccessHandler;
import com.placementsetu.security.RateLimitingFilter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = SecurityEndpointsAccessTest.DummyEndpointsController.class)
@Import({SecurityConfig.class, JwtAuthenticationEntryPoint.class, SecurityEndpointsAccessTest.DummyEndpointsController.class})
@TestPropertySource(properties = {
        "spring.main.log-startup-info=false",
        "spring.datasource.password=dummy-test-db-password",
        "app.jwt.secret=dummy-test-jwt-secret-at-least-32-bytes-long",
        "spring.security.oauth2.client.registration.google.client-id=dummy-google-client-id",
        "spring.security.oauth2.client.registration.google.client-secret=dummy-google-client-secret"
})
class SecurityEndpointsAccessTest {

    @SpringBootConfiguration
    @EnableAutoConfiguration(exclude = {DataSourceAutoConfiguration.class, HibernateJpaAutoConfiguration.class})
    static class TestConfig {
        @Bean
        CorsConfigurationSource corsConfigurationSource() {
            UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
            source.registerCorsConfiguration("/**", new CorsConfiguration());
            return source;
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private JwtFilter jwtFilter;

    @MockBean
    private RateLimitingFilter rateLimitingFilter;

    @MockBean
    private OAuth2LoginSuccessHandler oauth2LoginSuccessHandler;

    @RestController
    static class DummyEndpointsController {
        @GetMapping("/actuator/health")
        public String actuatorHealth() { return "UP"; }

        @GetMapping("/actuator/env")
        public String actuatorEnv() { return "env"; }

        @GetMapping("/v3/api-docs")
        public String apiDocs() { return "openapi"; }

        @GetMapping("/swagger-ui/index.html")
        public String swaggerUi() { return "swagger"; }

        @GetMapping("/swagger-ui.html")
        public String swaggerHtml() { return "swagger-html"; }

        @GetMapping("/api/v1/public/stats")
        public String publicStats() { return "stats"; }

        @GetMapping("/api/v1/auth/login")
        public String authLogin() { return "login"; }

        @GetMapping("/api/v1/students/me")
        public String studentMe() { return "me"; }
    }

    @BeforeEach
    void setUpFilters() throws Exception {
        doAnswer(inv -> {
            FilterChain chain = inv.getArgument(2);
            chain.doFilter((ServletRequest) inv.getArgument(0), (ServletResponse) inv.getArgument(1));
            return null;
        }).when(jwtFilter).doFilter(any(), any(), any());

        doAnswer(inv -> {
            FilterChain chain = inv.getArgument(2);
            chain.doFilter((ServletRequest) inv.getArgument(0), (ServletResponse) inv.getArgument(1));
            return null;
        }).when(rateLimitingFilter).doFilter(any(), any(), any());
    }

    @Test
    void unauthenticated_cannotAccessSensitiveActuatorOrSwagger() throws Exception {
        mockMvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/swagger-ui.html")).andExpect(status().isUnauthorized());
    }

    @Test
    void unauthenticated_canAccessPublicHealthAndAuthAndPublicPortal() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/public/stats")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/auth/login")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "STUDENT")
    void student_forbiddenFromActuatorAndSwagger() throws Exception {
        mockMvc.perform(get("/actuator/env")).andExpect(status().isForbidden());
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isForbidden());
        mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/students/me")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "PLACEMENT_OFFICER")
    void officer_forbiddenFromActuatorAndSwagger() throws Exception {
        mockMvc.perform(get("/actuator/env")).andExpect(status().isForbidden());
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isForbidden());
        mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void admin_canAccessActuatorAndSwagger() throws Exception {
        mockMvc.perform(get("/actuator/env")).andExpect(status().isOk());
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
        mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        mockMvc.perform(get("/swagger-ui.html")).andExpect(status().isOk());
    }
}
