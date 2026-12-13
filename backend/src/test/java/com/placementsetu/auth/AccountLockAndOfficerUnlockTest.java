package com.placementsetu.auth;

import com.placementsetu.audit.service.AuditService;
import com.placementsetu.auth.dto.LoginRequest;
import com.placementsetu.auth.repository.PasswordResetTokenRepository;
import com.placementsetu.auth.repository.RefreshTokenRepository;
import com.placementsetu.auth.service.impl.AuthServiceImpl;
import com.placementsetu.common.enums.AccountStatus;
import com.placementsetu.common.enums.ProfileApprovalStatus;
import com.placementsetu.common.enums.UserRole;
import com.placementsetu.exception.AccountLockedException;
import com.placementsetu.exception.UnauthorizedException;
import com.placementsetu.notification.service.EmailAgentService;
import com.placementsetu.notification.service.NotificationService;
import com.placementsetu.officer.service.impl.OfficerStudentServiceImpl;
import com.placementsetu.resume.repository.ResumeRepository;
import com.placementsetu.resume.storage.ResumeStorageService;
import com.placementsetu.security.JwtService;
import com.placementsetu.student.dto.StudentProfileResponse;
import com.placementsetu.student.entity.StudentProfile;
import com.placementsetu.student.repository.StudentProfileRepository;
import com.placementsetu.student.service.StudentProfileService;
import com.placementsetu.user.entity.User;
import com.placementsetu.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountLockAndOfficerUnlockTest {

    @Mock private UserRepository userRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private PasswordResetTokenRepository passwordResetTokenRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtService jwtService;
    @Mock private StudentProfileService studentProfileService;
    @Mock private EmailAgentService emailAgentService;
    @Mock private StudentProfileRepository studentProfileRepository;
    @Mock private NotificationService notificationService;
    @Mock private AuditService auditService;
    @Mock private ResumeRepository resumeRepository;
    @Mock private ResumeStorageService resumeStorageService;

    private AuthServiceImpl authService;
    private OfficerStudentServiceImpl officerStudentService;

    @BeforeEach
    void setUp() {
        authService = new AuthServiceImpl(
                userRepository, refreshTokenRepository, passwordResetTokenRepository,
                passwordEncoder, jwtService, studentProfileService, emailAgentService
        );
        officerStudentService = new OfficerStudentServiceImpl(
                studentProfileRepository, userRepository, studentProfileService,
                notificationService, auditService, resumeRepository, resumeStorageService
        );
    }

    @Test
    void fiveFailedLogins_locksAccountFor15Minutes_andExpiresAfter15Minutes() throws Exception {
        Instant t0 = Instant.parse("2026-12-08T10:00:00Z");
        ZoneId zone = ZoneId.systemDefault();
        Method setClock = AuthServiceImpl.class.getDeclaredMethod("setClock", Clock.class);
        setClock.setAccessible(true);
        setClock.invoke(authService, Clock.fixed(t0, zone));

        User student = User.builder()
                .id(UUID.randomUUID())
                .email("student@vidyapith.edu")
                .passwordHash("hashed")
                .role(UserRole.STUDENT)
                .accountStatus(AccountStatus.ACTIVE)
                .failedAttemptCount(0)
                .build();

        when(userRepository.findByEmailIgnoreCase("student@vidyapith.edu")).thenReturn(Optional.of(student));
        when(passwordEncoder.matches("wrong", "hashed")).thenReturn(false);

        LoginRequest wrongReq = new LoginRequest();
        wrongReq.setEmail("student@vidyapith.edu");
        wrongReq.setPassword("wrong");

        // Attempts 1..4 -> generic 401
        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> authService.login(wrongReq))
                    .isInstanceOf(UnauthorizedException.class)
                    .hasMessage("Invalid email or password");
        }

        // Attempt 5 -> locks account for 15 minutes
        assertThatThrownBy(() -> authService.login(wrongReq))
                .isInstanceOf(AccountLockedException.class)
                .hasMessageContaining("15 minutes");

        assertThat(student.getFailedAttemptCount()).isEqualTo(5);
        assertThat(student.getLockedAt()).isEqualTo(LocalDateTime.ofInstant(t0, zone));
        assertThat(student.getLockoutUntil()).isEqualTo(LocalDateTime.ofInstant(t0, zone).plusMinutes(15));

        // 16 minutes later -> lock expired; correct password succeeds and resets counters
        Instant t16 = t0.plusSeconds(16 * 60);
        setClock.invoke(authService, Clock.fixed(t16, zone));
        when(passwordEncoder.matches("correct", "hashed")).thenReturn(true);
        when(jwtService.generateAccessToken(any(), any(), any())).thenReturn("access-jwt");
        when(jwtService.generateRefreshToken(any())).thenReturn("refresh-jwt");
        when(jwtService.hashToken("refresh-jwt")).thenReturn("refresh-hash");

        LoginRequest okReq = new LoginRequest();
        okReq.setEmail("student@vidyapith.edu");
        okReq.setPassword("correct");

        var authResponse = authService.login(okReq);
        assertThat(authResponse.getAccessToken()).isEqualTo("access-jwt");
        assertThat(student.getFailedAttemptCount()).isZero();
        assertThat(student.getLockoutUntil()).isNull();
    }

    @Test
    void officerUnlock_clearsLockAndLogsAudit_andLockedFilterExcludesExpiredLocks() {
        UUID officerId = UUID.randomUUID();
        UUID profileId = UUID.randomUUID();
        UUID studentUserId = UUID.randomUUID();
        UUID expiredProfileId = UUID.randomUUID();
        UUID expiredUserId = UUID.randomUUID();

        User lockedUser = User.builder()
                .id(studentUserId).email("locked@vidyapith.edu").role(UserRole.STUDENT)
                .accountStatus(AccountStatus.ACTIVE).failedAttemptCount(5)
                .lockedAt(LocalDateTime.now().minusMinutes(2))
                .lockoutUntil(LocalDateTime.now().plusMinutes(13))
                .build();

        User expiredLockUser = User.builder()
                .id(expiredUserId).email("expired@vidyapith.edu").role(UserRole.STUDENT)
                .accountStatus(AccountStatus.ACTIVE).failedAttemptCount(5)
                .lockedAt(LocalDateTime.now().minusMinutes(20))
                .lockoutUntil(LocalDateTime.now().minusMinutes(5))
                .build();

        StudentProfile lockedProfile = StudentProfile.builder()
                .id(profileId).userId(studentUserId).fullName("Locked Student")
                .approvalStatus(ProfileApprovalStatus.APPROVED).build();

        StudentProfile expiredProfile = StudentProfile.builder()
                .id(expiredProfileId).userId(expiredUserId).fullName("Expired Lock Student")
                .approvalStatus(ProfileApprovalStatus.APPROVED).build();

        when(studentProfileRepository.findAll()).thenReturn(List.of(lockedProfile, expiredProfile));
        when(userRepository.findAllById(any())).thenReturn(List.of(lockedUser, expiredLockUser));
        when(studentProfileService.toResponse(eq(lockedProfile), eq("locked@vidyapith.edu")))
                .thenReturn(StudentProfileResponse.builder().id(profileId).fullName("Locked Student").email("locked@vidyapith.edu").build());

        Page<StudentProfileResponse> lockedPage = officerStudentService.getStudentProfiles(null, true, null, PageRequest.of(0, 15));
        assertThat(lockedPage.getTotalElements()).isEqualTo(1);
        assertThat(lockedPage.getContent().get(0).isAccountLocked()).isTrue();

        when(studentProfileRepository.findById(profileId)).thenReturn(Optional.of(lockedProfile));
        when(userRepository.findById(studentUserId)).thenReturn(Optional.of(lockedUser));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        StudentProfileResponse unlocked = officerStudentService.unlockStudentAccount(officerId, profileId);
        assertThat(unlocked.isAccountLocked()).isFalse();
        assertThat(lockedUser.getFailedAttemptCount()).isZero();
        assertThat(lockedUser.getLockoutUntil()).isNull();
        assertThat(lockedUser.getUnlockedBy()).isEqualTo(officerId);
        assertThat(lockedUser.getUnlockedAt()).isNotNull();

        verify(auditService).logEvent(eq(officerId), eq("ACCOUNT_UNLOCKED"), eq("USER"), eq(studentUserId), any());
    }

    @Test
    void officerStudentController_restrictsUnlockToOfficerAndAdmin() {
        PreAuthorize preAuthorize = com.placementsetu.officer.controller.OfficerStudentController.class.getAnnotation(PreAuthorize.class);
        assertThat(preAuthorize).isNotNull();
        assertThat(preAuthorize.value()).isEqualTo("hasAnyRole('PLACEMENT_OFFICER', 'ADMIN')");
    }
}
