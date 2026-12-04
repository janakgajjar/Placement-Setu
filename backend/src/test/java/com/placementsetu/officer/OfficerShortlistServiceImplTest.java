package com.placementsetu.officer;

import com.placementsetu.application.entity.Application;
import com.placementsetu.application.repository.ApplicationRepository;
import com.placementsetu.application.repository.ApplicationStatusHistoryRepository;
import com.placementsetu.audit.service.AuditService;
import com.placementsetu.common.enums.ApplicationStatus;
import com.placementsetu.common.enums.ShortlistStatus;
import com.placementsetu.company.entity.Company;
import com.placementsetu.company.repository.CompanyRepository;
import com.placementsetu.exception.BadRequestException;
import com.placementsetu.notification.entity.EmailOutbox;
import com.placementsetu.notification.repository.EmailOutboxRepository;
import com.placementsetu.notification.service.EmailOutboxDispatcher;
import com.placementsetu.notification.service.NotificationService;
import com.placementsetu.officer.dto.ShortlistEmailSummaryDto;
import com.placementsetu.officer.service.impl.OfficerShortlistServiceImpl;
import com.placementsetu.placement.entity.PlacementDrive;
import com.placementsetu.placement.repository.PlacementDriveRepository;
import com.placementsetu.resume.repository.ResumeRepository;
import com.placementsetu.shortlist.dto.ShortlistResponse;
import com.placementsetu.shortlist.entity.Shortlist;
import com.placementsetu.shortlist.entity.ShortlistItem;
import com.placementsetu.shortlist.repository.ShortlistItemRepository;
import com.placementsetu.shortlist.repository.ShortlistRepository;
import com.placementsetu.student.entity.StudentProfile;
import com.placementsetu.student.repository.StudentProfileRepository;
import com.placementsetu.user.entity.User;
import com.placementsetu.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OfficerShortlistServiceImplTest {

    @Mock private ShortlistRepository shortlistRepository;
    @Mock private ShortlistItemRepository shortlistItemRepository;
    @Mock private PlacementDriveRepository driveRepository;
    @Mock private CompanyRepository companyRepository;
    @Mock private ApplicationRepository applicationRepository;
    @Mock private ApplicationStatusHistoryRepository historyRepository;
    @Mock private StudentProfileRepository studentProfileRepository;
    @Mock private UserRepository userRepository;
    @Mock private ResumeRepository resumeRepository;
    @Mock private EmailOutboxRepository emailOutboxRepository;
    @Mock private EmailOutboxDispatcher emailOutboxDispatcher;
    @Mock private NotificationService notificationService;
    @Mock private AuditService auditService;

    @InjectMocks
    private OfficerShortlistServiceImpl officerShortlistService;

    private UUID officerUserId;
    private UUID shortlistId;
    private UUID driveId;
    private UUID companyId;
    private Shortlist submittedShortlist;
    private PlacementDrive drive;
    private Company company;

    @BeforeEach
    void setUp() {
        officerUserId = UUID.randomUUID();
        shortlistId = UUID.randomUUID();
        driveId = UUID.randomUUID();
        companyId = UUID.randomUUID();

        submittedShortlist = Shortlist.builder()
                .id(shortlistId)
                .placementDriveId(driveId)
                .status(ShortlistStatus.SUBMITTED)
                .interviewDate(LocalDate.now().plusDays(5))
                .interviewTime("11:00 AM")
                .interviewVenue("Main Auditorium")
                .interviewInstructions("Bring ID card")
                .build();
        drive = PlacementDrive.builder().id(driveId).companyId(companyId).jobTitle("Java Developer").build();
        company = Company.builder().id(companyId).userId(UUID.randomUUID()).companyName("Infosys").build();
    }

    @Test
    @DisplayName("Atomic batch pre-validation rejects entire trigger if any shortlisted app is SELECTED or WITHDRAWN")
    void testAtomicBatchValidationPreventsPartialProcessing() {
        UUID app1Id = UUID.randomUUID();
        UUID app2Id = UUID.randomUUID();
        UUID prof1Id = UUID.randomUUID();
        UUID user1Id = UUID.randomUUID();

        Application validApp = Application.builder().id(app1Id).placementDriveId(driveId).studentProfileId(prof1Id).status(ApplicationStatus.APPLIED).build();
        Application selectedApp = Application.builder().id(app2Id).placementDriveId(driveId).studentProfileId(UUID.randomUUID()).status(ApplicationStatus.SELECTED).build();

        when(shortlistRepository.findByIdForUpdate(shortlistId)).thenReturn(Optional.of(submittedShortlist));
        when(shortlistItemRepository.findByShortlistId(shortlistId)).thenReturn(List.of(
                ShortlistItem.builder().id(UUID.randomUUID()).shortlistId(shortlistId).applicationId(app1Id).placementDriveId(driveId).build(),
                ShortlistItem.builder().id(UUID.randomUUID()).shortlistId(shortlistId).applicationId(app2Id).placementDriveId(driveId).build()
        ));
        when(driveRepository.findById(driveId)).thenReturn(Optional.of(drive));
        when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));
        when(applicationRepository.findById(app1Id)).thenReturn(Optional.of(validApp));
        when(applicationRepository.findById(app2Id)).thenReturn(Optional.of(selectedApp));
        when(studentProfileRepository.findById(prof1Id)).thenReturn(Optional.of(StudentProfile.builder().id(prof1Id).userId(user1Id).fullName("Aarav").build()));
        when(userRepository.findById(user1Id)).thenReturn(Optional.of(User.builder().id(user1Id).email("aarav@vidyapith.edu").build()));

        assertThrows(BadRequestException.class, () -> officerShortlistService.sendInterviewInvitations(officerUserId, shortlistId));

        // Zero partial writes!
        assertEquals(ShortlistStatus.SUBMITTED, submittedShortlist.getStatus());
        assertEquals(ApplicationStatus.APPLIED, validApp.getStatus());
        verify(applicationRepository, never()).save(any());
        verify(notificationService, never()).notifyInterviewInvitation(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("Triggering invitations moves apps to INTERVIEW_SCHEDULED (never SELECTED), logs history/audit, and enqueues outbox")
    void testSendInterviewInvitationsSuccess() {
        UUID appId = UUID.randomUUID();
        UUID profileId = UUID.randomUUID();
        UUID studentUserId = UUID.randomUUID();

        Application app = Application.builder().id(appId).placementDriveId(driveId).studentProfileId(profileId).status(ApplicationStatus.SHORTLISTED).build();
        StudentProfile profile = StudentProfile.builder().id(profileId).userId(studentUserId).fullName("Diya Shah").build();
        User user = User.builder().id(studentUserId).email("diya@vidyapith.edu").build();

        when(shortlistRepository.findByIdForUpdate(shortlistId)).thenReturn(Optional.of(submittedShortlist));
        when(shortlistItemRepository.findByShortlistId(shortlistId)).thenReturn(List.of(
                ShortlistItem.builder().id(UUID.randomUUID()).shortlistId(shortlistId).applicationId(appId).placementDriveId(driveId).build()
        ));
        when(driveRepository.findById(driveId)).thenReturn(Optional.of(drive));
        when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));
        when(applicationRepository.findById(appId)).thenReturn(Optional.of(app));
        when(studentProfileRepository.findById(profileId)).thenReturn(Optional.of(profile));
        when(userRepository.findById(studentUserId)).thenReturn(Optional.of(user));
        when(shortlistRepository.save(any(Shortlist.class))).thenAnswer(inv -> inv.getArgument(0));

        ShortlistResponse resp = officerShortlistService.sendInterviewInvitations(officerUserId, shortlistId);

        assertEquals(ShortlistStatus.EMAIL_SENDING, resp.getStatus());
        assertEquals(ApplicationStatus.INTERVIEW_SCHEDULED, app.getStatus());
        assertNotEquals(ApplicationStatus.SELECTED, app.getStatus());
        verify(historyRepository).save(any());
        verify(auditService).logEvent(eq(officerUserId), eq("INTERVIEW_INVITATIONS_TRIGGERED"), eq("SHORTLIST"), eq(shortlistId), any());
        verify(notificationService).notifyInterviewInvitation(
                eq(shortlistId), eq(appId), eq(studentUserId), eq("Diya Shah"), eq("diya@vidyapith.edu"),
                eq("Infosys"), eq("Java Developer"), eq(submittedShortlist.getInterviewDate()),
                eq("11:00 AM"), eq("Main Auditorium"), eq("Bring ID card"));
    }

    @Test
    @DisplayName("Retry resets only FAILED rows (and SKIPPED only when mail ready), leaving SENT rows untouched")
    void testRetryFailedEmailsPreservesSent() {
        submittedShortlist.setStatus(ShortlistStatus.EMAIL_PARTIALLY_SENT);
        EmailOutbox failedItem = EmailOutbox.builder()
                .id(UUID.randomUUID())
                .shortlistId(shortlistId)
                .recipientEmail("fail@vidyapith.edu")
                .status("FAILED")
                .attempts(3)
                .maxAttempts(3)
                .lastError("SMTP timeout")
                .idempotencyKey("INTERVIEW_INVITE:" + shortlistId + ":app1")
                .build();

        when(shortlistRepository.findByIdForUpdate(shortlistId)).thenReturn(Optional.of(submittedShortlist));
        when(emailOutboxDispatcher.isMailDeliveryReady()).thenReturn(true);
        when(emailOutboxRepository.findByShortlistIdAndStatusIn(shortlistId, List.of("FAILED", "SKIPPED")))
                .thenReturn(List.of(failedItem));
        when(shortlistRepository.save(any(Shortlist.class))).thenAnswer(inv -> inv.getArgument(0));
        when(emailOutboxRepository.findByShortlistIdOrderByCreatedAtAsc(shortlistId)).thenReturn(List.of(failedItem));

        ShortlistEmailSummaryDto summary = officerShortlistService.retryFailedEmails(officerUserId, shortlistId);

        assertEquals(ShortlistStatus.EMAIL_SENDING, summary.getShortlistStatus());
        assertEquals("PENDING", failedItem.getStatus());
        assertEquals(0, failedItem.getAttempts());
        assertNull(failedItem.getLastError());
        assertEquals("INTERVIEW_INVITE:" + shortlistId + ":app1", failedItem.getIdempotencyKey());
    }

    @Test
    @DisplayName("Officer can request revision or reject with remarks")
    void testRevisionAndReject() {
        when(shortlistRepository.findByIdForUpdate(shortlistId)).thenReturn(Optional.of(submittedShortlist));
        when(shortlistRepository.save(any(Shortlist.class))).thenAnswer(inv -> inv.getArgument(0));
        when(driveRepository.findById(driveId)).thenReturn(Optional.of(drive));
        when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));
        when(shortlistItemRepository.findByShortlistId(shortlistId)).thenReturn(List.of());

        ShortlistResponse rev = officerShortlistService.requestRevision(officerUserId, shortlistId, "Please include CGPA >= 7.0");
        assertEquals(ShortlistStatus.REVISION_REQUESTED, rev.getStatus());

        submittedShortlist.setStatus(ShortlistStatus.SUBMITTED);
        UUID appId = UUID.randomUUID();
        Application appliedApp = Application.builder().id(appId).placementDriveId(driveId).status(ApplicationStatus.APPLIED).build();
        when(shortlistItemRepository.findByShortlistId(shortlistId)).thenReturn(List.of(
                ShortlistItem.builder().id(UUID.randomUUID()).shortlistId(shortlistId).applicationId(appId).placementDriveId(driveId).build()
        ));
        when(applicationRepository.findById(appId)).thenReturn(Optional.of(appliedApp));

        ShortlistResponse underRev = officerShortlistService.markUnderReview(officerUserId, shortlistId);
        assertEquals(ShortlistStatus.UNDER_REVIEW, underRev.getStatus());
        assertEquals(ApplicationStatus.UNDER_REVIEW, appliedApp.getStatus());

        ShortlistResponse rej = officerShortlistService.rejectShortlist(officerUserId, shortlistId, "Drive cancelled by recruiter");
        assertEquals(ShortlistStatus.REJECTED, rej.getStatus());
    }
}
