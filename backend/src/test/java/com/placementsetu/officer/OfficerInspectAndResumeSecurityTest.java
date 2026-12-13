package com.placementsetu.officer;

import com.placementsetu.common.enums.DriveStatus;
import com.placementsetu.common.enums.UserRole;
import com.placementsetu.config.SecurityConfig;
import com.placementsetu.officer.controller.OfficerDriveController;
import com.placementsetu.officer.controller.OfficerStudentController;
import com.placementsetu.officer.service.OfficerDriveService;
import com.placementsetu.officer.service.OfficerStudentService;
import com.placementsetu.placement.dto.DriveResponse;
import com.placementsetu.resume.service.ResumeService;
import com.placementsetu.security.CustomUserDetails;
import com.placementsetu.security.JwtAuthenticationEntryPoint;
import com.placementsetu.security.JwtFilter;
import com.placementsetu.security.OAuth2LoginSuccessHandler;
import com.placementsetu.security.RateLimitingFilter;
import com.placementsetu.student.dto.StudentProfileResponse;
import com.placementsetu.user.entity.User;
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
import org.springframework.core.io.ByteArrayResource;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {OfficerStudentController.class, OfficerDriveController.class})
@Import({SecurityConfig.class, JwtAuthenticationEntryPoint.class, OfficerStudentController.class, OfficerDriveController.class})
@TestPropertySource(properties = {
        "spring.main.log-startup-info=false",
        "spring.datasource.password=dummy-test-db-password",
        "app.jwt.secret=dummy-test-jwt-secret-at-least-32-bytes-long",
        "spring.security.oauth2.client.registration.google.client-id=dummy-google-client-id",
        "spring.security.oauth2.client.registration.google.client-secret=dummy-google-client-secret"
})
class OfficerInspectAndResumeSecurityTest {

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

    @Autowired private MockMvc mockMvc;

    @MockBean private JwtFilter jwtFilter;
    @MockBean private RateLimitingFilter rateLimitingFilter;
    @MockBean private OAuth2LoginSuccessHandler oauth2LoginSuccessHandler;
    @MockBean private OfficerStudentService officerStudentService;
    @MockBean private OfficerDriveService officerDriveService;

    @BeforeEach
    void setUp() throws Exception {
        doAnswer(inv -> {
            ((FilterChain) inv.getArgument(2)).doFilter((ServletRequest) inv.getArgument(0), (ServletResponse) inv.getArgument(1));
            return null;
        }).when(jwtFilter).doFilter(any(), any(), any());

        doAnswer(inv -> {
            ((FilterChain) inv.getArgument(2)).doFilter((ServletRequest) inv.getArgument(0), (ServletResponse) inv.getArgument(1));
            return null;
        }).when(rateLimitingFilter).doFilter(any(), any(), any());
    }

    private CustomUserDetails principalFor(UserRole role) {
        return new CustomUserDetails(User.builder()
                .id(UUID.randomUUID())
                .email(role.name().toLowerCase() + "@vidyapith.edu")
                .passwordHash("hash")
                .role(role)
                .build());
    }

    @Test
    @WithMockUser(roles = "STUDENT")
    void student_cannotAccessOfficerResumeUnlockOrDriveInspect() throws Exception {
        UUID id = UUID.randomUUID();
        mockMvc.perform(get("/api/v1/placement-officers/students/" + id + "/resume")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/placement-officers/students/" + id + "/unlock")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/placement-officers/drives/" + id)).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "COMPANY")
    void company_cannotAccessOfficerResumeUnlockOrDriveInspect() throws Exception {
        UUID id = UUID.randomUUID();
        mockMvc.perform(get("/api/v1/placement-officers/students/" + id + "/resume")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/placement-officers/students/" + id + "/unlock")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/placement-officers/drives/" + id)).andExpect(status().isForbidden());
    }

    @Test
    void officerAndAdmin_canInspectResumeUnlockAndDriveDetails() throws Exception {
        UUID profileId = UUID.randomUUID();
        UUID driveId = UUID.randomUUID();

        when(officerStudentService.loadStudentResume(profileId))
                .thenReturn(new ResumeService.ResumeDownloadPayload(
                        new ByteArrayResource("%PDF-1.4 dummy".getBytes(StandardCharsets.UTF_8)),
                        "resume.pdf",
                        "application/pdf"
                ));
        when(officerStudentService.unlockStudentAccount(any(), any()))
                .thenReturn(StudentProfileResponse.builder().id(profileId).accountLocked(false).build());
        when(officerDriveService.getDriveDetails(driveId))
                .thenReturn(DriveResponse.builder().id(driveId).jobTitle("SDE").status(DriveStatus.PENDING_APPROVAL).applicantCount(7L).build());

        for (UserRole role : new UserRole[]{UserRole.PLACEMENT_OFFICER, UserRole.ADMIN}) {
            mockMvc.perform(get("/api/v1/placement-officers/students/" + profileId + "/resume").with(user(principalFor(role))))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Disposition", "inline; filename=\"resume.pdf\""));

            mockMvc.perform(post("/api/v1/placement-officers/students/" + profileId + "/unlock").with(user(principalFor(role))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.accountLocked").value(false));

            mockMvc.perform(get("/api/v1/placement-officers/drives/" + driveId).with(user(principalFor(role))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.applicantCount").value(7));
        }
    }
}
