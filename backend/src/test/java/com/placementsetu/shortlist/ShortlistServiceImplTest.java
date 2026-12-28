package com.placementsetu.shortlist;

import com.placementsetu.application.entity.Application;
import com.placementsetu.application.repository.ApplicationRepository;
import com.placementsetu.audit.service.AuditService;
import com.placementsetu.common.enums.ApplicationStatus;
import com.placementsetu.common.enums.DriveStatus;
import com.placementsetu.common.enums.ShortlistStatus;
import com.placementsetu.company.entity.Company;
import com.placementsetu.company.repository.CompanyRepository;
import com.placementsetu.exception.BadRequestException;
import com.placementsetu.notification.service.NotificationService;
import com.placementsetu.placement.entity.PlacementDrive;
import com.placementsetu.placement.repository.PlacementDriveRepository;
import com.placementsetu.resume.repository.ResumeRepository;
import com.placementsetu.shortlist.dto.ShortlistResponse;
import com.placementsetu.shortlist.dto.SubmitShortlistRequest;
import com.placementsetu.shortlist.entity.Shortlist;
import com.placementsetu.shortlist.entity.ShortlistItem;
import com.placementsetu.shortlist.repository.ShortlistItemRepository;
import com.placementsetu.shortlist.repository.ShortlistRepository;
import com.placementsetu.shortlist.service.impl.ShortlistServiceImpl;
import com.placementsetu.student.repository.StudentProfileRepository;
import com.placementsetu.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ShortlistServiceImplTest {

    @Mock private ShortlistRepository shortlistRepository;
    @Mock private ShortlistItemRepository shortlistItemRepository;
    @Mock private PlacementDriveRepository driveRepository;
    @Mock private CompanyRepository companyRepository;
    @Mock private ApplicationRepository applicationRepository;
    @Mock private StudentProfileRepository studentProfileRepository;
    @Mock private UserRepository userRepository;
    @Mock private ResumeRepository resumeRepository;
    @Mock private NotificationService notificationService;
    @Mock private AuditService auditService;

    @InjectMocks
    private ShortlistServiceImpl shortlistService;

    private UUID companyUserId;
    private UUID companyId;
    private UUID driveId;
    private UUID shortlistId;
    private UUID appId;
    private Company company;
    private PlacementDrive closedDrive;
    private Shortlist draftShortlist;

    @BeforeEach
    void setUp() {
        companyUserId = UUID.randomUUID();
        companyId = UUID.randomUUID();
        driveId = UUID.randomUUID();
        shortlistId = UUID.randomUUID();
        appId = UUID.randomUUID();

        company = Company.builder().id(companyId).userId(companyUserId).companyName("TCS").build();
        closedDrive = PlacementDrive.builder()
                .id(driveId)
                .companyId(companyId)
                .jobTitle("Backend Engineer")
                .status(DriveStatus.CLOSED)
                .registrationEnd(LocalDateTime.now().minusDays(1))
                .build();
        draftShortlist = Shortlist.builder()
                .id(shortlistId)
                .placementDriveId(driveId)
                .status(ShortlistStatus.DRAFT)
                .build();
    }

    @Test
    @DisplayName("Rejects shortlist access if company does not own the drive")
    void testOwnershipIdorRejected() {
        PlacementDrive otherDrive = PlacementDrive.builder()
                .id(driveId)
                .companyId(UUID.randomUUID())
                .status(DriveStatus.CLOSED)
                .build();
        when(companyRepository.findByUserId(companyUserId)).thenReturn(Optional.of(company));
        when(driveRepository.findById(driveId)).thenReturn(Optional.of(otherDrive));

        assertThrows(AccessDeniedException.class, () -> shortlistService.getShortlist(companyUserId, driveId));
    }

    @Test
    @DisplayName("Rejects shortlisting if drive is PUBLISHED and deadline has not passed")
    void testDriveClosureEnforced() {
        PlacementDrive activeDrive = PlacementDrive.builder()
                .id(driveId)
                .companyId(companyId)
                .status(DriveStatus.PUBLISHED)
                .registrationEnd(LocalDateTime.now().plusDays(2))
                .build();
        when(companyRepository.findByUserId(companyUserId)).thenReturn(Optional.of(company));
        when(driveRepository.findById(driveId)).thenReturn(Optional.of(activeDrive));

        assertThrows(BadRequestException.class, () -> shortlistService.getShortlist(companyUserId, driveId));
    }

    @Test
    @DisplayName("Rejects adding cross-drive application and prevents duplicates")
    void testCrossDriveAndDuplicateRejected() {
        Application otherDriveApp = Application.builder()
                .id(appId)
                .placementDriveId(UUID.randomUUID())
                .status(ApplicationStatus.APPLIED)
                .build();

        when(companyRepository.findByUserId(companyUserId)).thenReturn(Optional.of(company));
        when(driveRepository.findById(driveId)).thenReturn(Optional.of(closedDrive));
        when(shortlistRepository.findByPlacementDriveId(driveId)).thenReturn(Optional.of(draftShortlist));
        when(applicationRepository.findById(appId)).thenReturn(Optional.of(otherDriveApp));

        assertThrows(BadRequestException.class, () -> shortlistService.addCandidate(companyUserId, driveId, appId));

        Application validApp = Application.builder()
                .id(appId)
                .placementDriveId(driveId)
                .status(ApplicationStatus.APPLIED)
                .build();
        when(applicationRepository.findById(appId)).thenReturn(Optional.of(validApp));
        when(shortlistItemRepository.existsByShortlistIdAndApplicationId(shortlistId, appId)).thenReturn(true);

        assertThrows(BadRequestException.class, () -> shortlistService.addCandidate(companyUserId, driveId, appId));
    }

    @Test
    @DisplayName("Rejects WITHDRAWN, REJECTED, and SELECTED applications")
    void testIneligibleApplicationStatusesRejected() {
        when(companyRepository.findByUserId(companyUserId)).thenReturn(Optional.of(company));
        when(driveRepository.findById(driveId)).thenReturn(Optional.of(closedDrive));
        when(shortlistRepository.findByPlacementDriveId(driveId)).thenReturn(Optional.of(draftShortlist));

        for (ApplicationStatus bad : List.of(ApplicationStatus.WITHDRAWN, ApplicationStatus.REJECTED, ApplicationStatus.SELECTED)) {
            Application app = Application.builder().id(appId).placementDriveId(driveId).status(bad).build();
            when(applicationRepository.findById(appId)).thenReturn(Optional.of(app));
            assertThrows(BadRequestException.class, () -> shortlistService.addCandidate(companyUserId, driveId, appId));
        }
    }

    @Test
    @DisplayName("Allows adding and removing candidates in DRAFT and REVISION_REQUESTED without mutating ApplicationStatus")
    void testAddRemoveInDraftAndRevisionRequested() {
        Application app = Application.builder()
                .id(appId)
                .studentProfileId(UUID.randomUUID())
                .placementDriveId(driveId)
                .status(ApplicationStatus.APPLIED)
                .build();

        when(companyRepository.findByUserId(companyUserId)).thenReturn(Optional.of(company));
        when(driveRepository.findById(driveId)).thenReturn(Optional.of(closedDrive));
        when(shortlistRepository.findByPlacementDriveId(driveId)).thenReturn(Optional.of(draftShortlist));
        when(applicationRepository.findById(appId)).thenReturn(Optional.of(app));
        when(shortlistItemRepository.existsByShortlistIdAndApplicationId(shortlistId, appId)).thenReturn(false);
        when(shortlistItemRepository.findByShortlistId(shortlistId)).thenReturn(List.of());

        shortlistService.addCandidate(companyUserId, driveId, appId);
        verify(shortlistItemRepository).save(any(ShortlistItem.class));
        assertEquals(ApplicationStatus.APPLIED, app.getStatus());
        verify(applicationRepository, never()).save(any());

        // Now test removal in REVISION_REQUESTED
        draftShortlist.setStatus(ShortlistStatus.REVISION_REQUESTED);
        when(shortlistItemRepository.existsByShortlistIdAndApplicationId(shortlistId, appId)).thenReturn(true);
        shortlistService.removeCandidate(companyUserId, driveId, appId);
        verify(shortlistItemRepository).deleteByShortlistIdAndApplicationId(shortlistId, appId);
    }

    @Test
    @DisplayName("Validates interview date/time/venue on submit and locks company editing after SUBMITTED")
    void testSubmitValidationAndLock() {
        when(companyRepository.findByUserId(companyUserId)).thenReturn(Optional.of(company));
        when(driveRepository.findById(driveId)).thenReturn(Optional.of(closedDrive));
        when(shortlistRepository.findByPlacementDriveId(driveId)).thenReturn(Optional.of(draftShortlist));
        when(shortlistItemRepository.countByShortlistId(shortlistId)).thenReturn(1L);

        // Past/today IST date rejected
        LocalDate todayIst = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        SubmitShortlistRequest pastReq = new SubmitShortlistRequest(todayIst, "10:00 AM", "Hall A", null);
        assertThrows(BadRequestException.class, () -> shortlistService.submitShortlist(companyUserId, driveId, pastReq));

        // Valid submission succeeds
        SubmitShortlistRequest validReq = new SubmitShortlistRequest(todayIst.plusDays(3), "10:30 AM", "Seminar Hall", "Carry ID");
        when(shortlistRepository.save(any(Shortlist.class))).thenAnswer(inv -> inv.getArgument(0));
        when(shortlistItemRepository.findByShortlistId(shortlistId)).thenReturn(List.of());

        ShortlistResponse resp = shortlistService.submitShortlist(companyUserId, driveId, validReq);
        assertEquals(ShortlistStatus.SUBMITTED, resp.getStatus());
        assertNotNull(draftShortlist.getSubmittedAt());
        verify(notificationService).notifyShortlistSubmitted(shortlistId, driveId, "Backend Engineer", "TCS", 1);

        // Editing locked after SUBMITTED
        assertThrows(BadRequestException.class, () -> shortlistService.addCandidate(companyUserId, driveId, appId));
        assertThrows(BadRequestException.class, () -> shortlistService.removeCandidate(companyUserId, driveId, appId));
    }
}
