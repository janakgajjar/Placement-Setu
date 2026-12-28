package com.placementsetu.application;

import com.placementsetu.application.entity.Application;
import com.placementsetu.application.repository.ApplicationRepository;
import com.placementsetu.application.repository.ApplicationStatusHistoryRepository;
import com.placementsetu.application.service.impl.ApplicationServiceImpl;
import com.placementsetu.audit.service.AuditService;
import com.placementsetu.common.enums.DriveStatus;
import com.placementsetu.common.enums.ProfileApprovalStatus;
import com.placementsetu.company.entity.Company;
import com.placementsetu.company.repository.CompanyRepository;
import com.placementsetu.exception.BadRequestException;
import com.placementsetu.matching.service.SkillNormalizer;
import com.placementsetu.notification.service.NotificationService;
import com.placementsetu.placement.entity.DriveSkill;
import com.placementsetu.placement.entity.DriveSkillId;
import com.placementsetu.placement.entity.PlacementDrive;
import com.placementsetu.placement.repository.DriveSkillRepository;
import com.placementsetu.placement.repository.PlacementDriveRepository;
import com.placementsetu.policy.service.PlacementPolicyService;
import com.placementsetu.profilevalidation.ProfileValidationService;
import com.placementsetu.resume.repository.ResumeRepository;
import com.placementsetu.shortlist.repository.ShortlistItemRepository;
import com.placementsetu.shortlist.repository.ShortlistRepository;
import com.placementsetu.student.dto.StudentDriveDto;
import com.placementsetu.student.entity.Skill;
import com.placementsetu.student.entity.StudentProfile;
import com.placementsetu.student.entity.StudentSkill;
import com.placementsetu.student.repository.CertificationRepository;
import com.placementsetu.student.repository.ProjectRepository;
import com.placementsetu.student.repository.SkillRepository;
import com.placementsetu.student.repository.StudentProfileRepository;
import com.placementsetu.student.repository.StudentSkillRepository;
import com.placementsetu.student.service.impl.StudentProfileServiceImpl;
import com.placementsetu.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SkillMatchingApplyTest {

    @Mock private ApplicationRepository applicationRepository;
    @Mock private ApplicationStatusHistoryRepository historyRepository;
    @Mock private StudentProfileRepository studentProfileRepository;
    @Mock private PlacementDriveRepository driveRepository;
    @Mock private CompanyRepository companyRepository;
    @Mock private UserRepository userRepository;
    @Mock private NotificationService notificationService;
    @Mock private ProfileValidationService profileValidationService;
    @Mock private DriveSkillRepository driveSkillRepository;
    @Mock private StudentSkillRepository studentSkillRepository;
    @Mock private SkillRepository skillRepository;
    @Mock private AuditService auditService;
    @Mock private ShortlistRepository shortlistRepository;
    @Mock private ShortlistItemRepository shortlistItemRepository;
    @Mock private ResumeRepository resumeRepository;
    @Mock private ProjectRepository projectRepository;
    @Mock private CertificationRepository certificationRepository;

    private final PlacementPolicyService policyService = new PlacementPolicyService();
    private ApplicationServiceImpl applicationService;
    private StudentProfileServiceImpl studentProfileService;

    @BeforeEach
    void setUp() {
        applicationService = new ApplicationServiceImpl(
                applicationRepository, historyRepository, studentProfileRepository,
                driveRepository, companyRepository, userRepository, notificationService,
                profileValidationService, policyService, driveSkillRepository,
                studentSkillRepository, skillRepository, auditService,
                shortlistRepository, shortlistItemRepository, resumeRepository
        );
        studentProfileService = new StudentProfileServiceImpl(
                studentProfileRepository, skillRepository, studentSkillRepository,
                projectRepository, certificationRepository, resumeRepository,
                userRepository, profileValidationService, applicationRepository,
                notificationService, driveRepository, driveSkillRepository,
                companyRepository, policyService, auditService
        );
    }

    @Test
    void skillNormalizer_handlesCasePunctuationAndAliases() {
        SkillNormalizer normalizer = new SkillNormalizer();
        assertThat(normalizer.normalize("  React.JS! ")).isEqualTo("react");
        assertThat(normalizer.normalize("ReactJS")).isEqualTo("react");
        assertThat(normalizer.normalize("Spring-Boot")).isEqualTo("springboot");
        assertThat(normalizer.normalize("cpp")).isEqualTo("c++");

        SkillNormalizer.SkillMatchResult match = normalizer.matchSkills(
                List.of("ReactJS", "Spring Boot"),
                List.of("React.js", "Spring-Boot", "PostgreSQL")
        );
        assertThat(match.matched()).isFalse();
        assertThat(match.matchedSkills()).containsExactly("React.js", "Spring-Boot");
        assertThat(match.missingSkills()).containsExactly("PostgreSQL");
    }

    @Test
    void apply_rejectsWhenMandatorySkillIsMissing() {
        UUID userId = UUID.randomUUID();
        UUID profileId = UUID.randomUUID();
        UUID driveId = UUID.randomUUID();
        UUID skillPythonId = UUID.randomUUID();
        UUID skillSqlId = UUID.randomUUID();

        StudentProfile profile = StudentProfile.builder()
                .id(profileId).userId(userId).fullName("Aarav")
                .approvalStatus(ProfileApprovalStatus.APPROVED)
                .cgpa(new BigDecimal("8.50")).backlogs(0).build();

        PlacementDrive drive = PlacementDrive.builder()
                .id(driveId).companyId(UUID.randomUUID()).jobTitle("Backend Engineer")
                .status(DriveStatus.PUBLISHED)
                .registrationStart(LocalDateTime.now().minusDays(1))
                .registrationEnd(LocalDateTime.now().plusDays(5))
                .build();

        when(studentProfileRepository.findByUserId(userId)).thenReturn(Optional.of(profile));
        when(driveRepository.findById(driveId)).thenReturn(Optional.of(drive));
        when(profileValidationService.isProfileComplete(profile)).thenReturn(true);
        when(profileValidationService.hasCompletedResumeUpload(profile)).thenReturn(true);

        Skill javaSkill = Skill.builder().id(UUID.randomUUID()).name("Java").build();
        Skill pythonSkill = Skill.builder().id(skillPythonId).name("Python").build();
        Skill sqlSkill = Skill.builder().id(skillSqlId).name("SQL").build();

        when(studentSkillRepository.findByStudentProfileId(profileId))
                .thenReturn(List.of(new StudentSkill(profile, javaSkill)));
        when(driveSkillRepository.findByDriveId(driveId))
                .thenReturn(List.of(
                        new DriveSkill(new DriveSkillId(driveId, skillPythonId)),
                        new DriveSkill(new DriveSkillId(driveId, skillSqlId))
                ));
        when(skillRepository.findById(skillPythonId)).thenReturn(Optional.of(pythonSkill));
        when(skillRepository.findById(skillSqlId)).thenReturn(Optional.of(sqlSkill));

        assertThatThrownBy(() -> applicationService.apply(userId, driveId))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Missing required skills: Python, SQL");

        verify(applicationRepository, never()).save(any());
    }

    @Test
    void apply_succeedsWithNormalizedAliasSkills_andListDrivesUsesBatchQueries() {
        UUID userId = UUID.randomUUID();
        UUID profileId = UUID.randomUUID();
        UUID companyId = UUID.randomUUID();
        UUID driveId = UUID.randomUUID();
        UUID reactSkillId = UUID.randomUUID();

        StudentProfile profile = StudentProfile.builder()
                .id(profileId).userId(userId).fullName("Diya")
                .approvalStatus(ProfileApprovalStatus.APPROVED)
                .cgpa(new BigDecimal("8.80")).backlogs(0).build();

        Company company = Company.builder().id(companyId).companyName("TCS").build();
        PlacementDrive drive = PlacementDrive.builder()
                .id(driveId).companyId(companyId).jobTitle("Frontend Dev")
                .status(DriveStatus.PUBLISHED)
                .registrationStart(LocalDateTime.now().minusDays(1))
                .registrationEnd(LocalDateTime.now().plusDays(5))
                .build();

        Skill studentReactJs = Skill.builder().id(UUID.randomUUID()).name("ReactJS").build();
        Skill driveReact = Skill.builder().id(reactSkillId).name("React.js").build();

        when(studentProfileRepository.findByUserId(userId)).thenReturn(Optional.of(profile));
        when(studentSkillRepository.findByStudentProfileId(profileId))
                .thenReturn(List.of(new StudentSkill(profile, studentReactJs)));

        // Verify getEligibleDrives uses batch findByDriveIdIn (never per-drive findByDriveId)
        when(driveRepository.findByStatus(DriveStatus.PUBLISHED, PageRequest.of(0, 10)))
                .thenReturn(new PageImpl<>(List.of(drive)));
        when(companyRepository.findAllById(List.of(companyId))).thenReturn(List.of(company));
        when(driveSkillRepository.findByDriveIdIn(List.of(driveId)))
                .thenReturn(List.of(new DriveSkill(new DriveSkillId(driveId, reactSkillId))));
        when(skillRepository.findAllById(List.of(reactSkillId))).thenReturn(List.of(driveReact));

        Page<StudentDriveDto> page = studentProfileService.getEligibleDrives(userId, PageRequest.of(0, 10));
        assertThat(page.getContent()).hasSize(1);
        StudentDriveDto dto = page.getContent().get(0);
        assertThat(dto.isSkillMatched()).isTrue();
        assertThat(dto.getMatchedSkills()).containsExactly("React.js");
        assertThat(dto.getMissingSkills()).isEmpty();
        verify(driveSkillRepository, never()).findByDriveId(any());

        // Now verify apply() succeeds with alias match
        when(driveRepository.findById(driveId)).thenReturn(Optional.of(drive));
        when(profileValidationService.isProfileComplete(profile)).thenReturn(true);
        when(profileValidationService.hasCompletedResumeUpload(profile)).thenReturn(true);
        when(driveSkillRepository.findByDriveId(driveId))
                .thenReturn(List.of(new DriveSkill(new DriveSkillId(driveId, reactSkillId))));
        when(skillRepository.findById(reactSkillId)).thenReturn(Optional.of(driveReact));
        when(applicationRepository.findByStudentProfileIdAndPlacementDriveId(profileId, driveId))
                .thenReturn(Optional.empty());
        when(applicationRepository.save(any(Application.class))).thenAnswer(inv -> {
            Application a = inv.getArgument(0);
            a.setId(UUID.randomUUID());
            return a;
        });
        when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));

        var response = applicationService.apply(userId, driveId);
        assertThat(response).isNotNull();
        assertThat(response.getId()).isNotNull();
    }
}
