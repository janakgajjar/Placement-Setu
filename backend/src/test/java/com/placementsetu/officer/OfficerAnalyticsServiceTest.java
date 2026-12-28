package com.placementsetu.officer;

import com.placementsetu.application.entity.Application;
import com.placementsetu.application.repository.ApplicationRepository;
import com.placementsetu.common.enums.ApplicationStatus;
import com.placementsetu.common.enums.DriveStatus;
import com.placementsetu.common.enums.ProfileApprovalStatus;
import com.placementsetu.company.entity.Company;
import com.placementsetu.company.repository.CompanyRepository;
import com.placementsetu.officer.dto.OfficerAnalyticsResponse;
import com.placementsetu.officer.service.OfficerAnalyticsService;
import com.placementsetu.placement.entity.PlacementDrive;
import com.placementsetu.placement.repository.PlacementDriveRepository;
import com.placementsetu.student.entity.StudentProfile;
import com.placementsetu.student.repository.StudentProfileRepository;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OfficerAnalyticsServiceTest {

    @Mock
    private StudentProfileRepository studentProfileRepository;
    @Mock
    private CompanyRepository companyRepository;
    @Mock
    private PlacementDriveRepository placementDriveRepository;
    @Mock
    private ApplicationRepository applicationRepository;

    @InjectMocks
    private OfficerAnalyticsService officerAnalyticsService;

    @Test
    void getAnalyticsAndExportExcel_returnsRealAggregationsAndFiveSheetWorkbook() throws Exception {
        UUID s1Id = UUID.randomUUID();
        UUID s2Id = UUID.randomUUID();
        UUID c1Id = UUID.randomUUID();
        UUID d1Id = UUID.randomUUID();

        StudentProfile s1 = StudentProfile.builder()
                .id(s1Id).userId(UUID.randomUUID()).fullName("Aarav Patel")
                .course("MCA").graduationYear((short) 2026)
                .cgpa(new BigDecimal("8.50"))
                .approvalStatus(ProfileApprovalStatus.APPROVED)
                .build();
        StudentProfile s2 = StudentProfile.builder()
                .id(s2Id).userId(UUID.randomUUID()).fullName("Diya Shah")
                .course("BCA").graduationYear((short) 2026)
                .cgpa(new BigDecimal("7.40"))
                .approvalStatus(ProfileApprovalStatus.SUBMITTED)
                .build();

        Company c1 = Company.builder().id(c1Id).userId(UUID.randomUUID()).companyName("TCS").build();

        PlacementDrive d1 = PlacementDrive.builder()
                .id(d1Id).companyId(c1Id).jobTitle("Software Engineer")
                .ctc(new BigDecimal("6.50")).vacancies(5)
                .status(DriveStatus.PUBLISHED)
                .registrationStart(LocalDateTime.now().minusDays(5))
                .registrationEnd(LocalDateTime.now().plusDays(10))
                .build();

        Application a1 = Application.builder()
                .id(UUID.randomUUID()).studentProfileId(s1Id).placementDriveId(d1Id)
                .status(ApplicationStatus.SELECTED).appliedAt(LocalDateTime.now().minusDays(2))
                .build();

        when(studentProfileRepository.findAll()).thenReturn(List.of(s1, s2));
        when(companyRepository.findAll()).thenReturn(List.of(c1));
        when(placementDriveRepository.findAll()).thenReturn(List.of(d1));
        when(applicationRepository.findAll()).thenReturn(List.of(a1));

        OfficerAnalyticsResponse response = officerAnalyticsService.getAnalytics(null, null, null);

        assertThat(response.isDemoData()).isFalse();
        assertThat(response.getDataSource()).isEqualTo("LIVE_DATABASE");
        assertThat(response.getRegisteredStudents()).isEqualTo(2);
        assertThat(response.getEligibleStudents()).isEqualTo(1);
        assertThat(response.getPlacedStudents()).isEqualTo(1);
        assertThat(response.getNotPlacedStudents()).isEqualTo(1);
        assertThat(response.getPlacementPercentage()).isEqualTo(100.0);
        assertThat(response.getTotalCompanies()).isEqualTo(1);
        assertThat(response.getActiveDrives()).isEqualTo(1);
        assertThat(response.getAveragePackage()).isEqualByComparingTo("6.50");

        byte[] xlsxBytes = officerAnalyticsService.exportAnalyticsExcel(null, null, null);
        assertThat(xlsxBytes).isNotEmpty();

        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsxBytes))) {
            assertThat(wb.getNumberOfSheets()).isEqualTo(5);
            assertThat(wb.getSheetName(0)).isEqualTo("Executive Summary");
            assertThat(wb.getSheetName(1)).isEqualTo("Student Analytics");
            assertThat(wb.getSheetName(2)).isEqualTo("Course Analytics");
            assertThat(wb.getSheetName(3)).isEqualTo("Company Analytics");
            assertThat(wb.getSheetName(4)).isEqualTo("Academic Year Trends");
        }
    }
}
