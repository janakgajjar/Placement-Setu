package com.placementsetu.officer.service;

import com.placementsetu.application.entity.Application;
import com.placementsetu.application.repository.ApplicationRepository;
import com.placementsetu.common.enums.ApplicationStatus;
import com.placementsetu.common.enums.DriveStatus;
import com.placementsetu.common.enums.ProfileApprovalStatus;
import com.placementsetu.company.entity.Company;
import com.placementsetu.company.repository.CompanyRepository;
import com.placementsetu.officer.dto.OfficerAnalyticsResponse;
import com.placementsetu.officer.dto.OfficerAnalyticsResponse.*;
import com.placementsetu.placement.entity.PlacementDrive;
import com.placementsetu.placement.repository.PlacementDriveRepository;
import com.placementsetu.student.entity.StudentProfile;
import com.placementsetu.student.repository.StudentProfileRepository;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OfficerAnalyticsService {

    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM");

    private final StudentProfileRepository studentProfileRepository;
    private final CompanyRepository companyRepository;
    private final PlacementDriveRepository placementDriveRepository;
    private final ApplicationRepository applicationRepository;

    public OfficerAnalyticsResponse getAnalytics(Short academicYear, String course, UUID companyId) {
        List<StudentProfile> allStudents = studentProfileRepository.findAll();
        List<Company> allCompanies = companyRepository.findAll();
        List<PlacementDrive> allDrives = placementDriveRepository.findAll();
        List<Application> allApplications = applicationRepository.findAll();

        String normalizedCourse = (course != null && !course.isBlank()) ? course.trim() : null;

        // Filter students by academicYear & course
        List<StudentProfile> filteredStudents = allStudents.stream()
                .filter(s -> academicYear == null || academicYear.equals(s.getGraduationYear()))
                .filter(s -> normalizedCourse == null || (s.getCourse() != null && s.getCourse().equalsIgnoreCase(normalizedCourse)))
                .toList();

        Set<UUID> filteredStudentIds = filteredStudents.stream()
                .map(StudentProfile::getId)
                .collect(Collectors.toSet());

        // Filter drives by companyId, academicYear, course
        List<PlacementDrive> filteredDrives = allDrives.stream()
                .filter(d -> companyId == null || companyId.equals(d.getCompanyId()))
                .filter(d -> academicYear == null || d.getGraduationYear() == null || academicYear.equals(d.getGraduationYear()))
                .filter(d -> normalizedCourse == null || d.getRequiredCourse() == null || d.getRequiredCourse().isBlank()
                        || d.getRequiredCourse().equalsIgnoreCase(normalizedCourse))
                .toList();

        Set<UUID> filteredDriveIds = filteredDrives.stream()
                .map(PlacementDrive::getId)
                .collect(Collectors.toSet());

        Map<UUID, PlacementDrive> driveMap = allDrives.stream()
                .collect(Collectors.toMap(PlacementDrive::getId, d -> d));

        Map<UUID, Company> companyMap = allCompanies.stream()
                .collect(Collectors.toMap(Company::getId, c -> c));

        // Filter applications belonging to filtered students & filtered drives
        List<Application> filteredApplications = allApplications.stream()
                .filter(a -> filteredStudentIds.contains(a.getStudentProfileId()))
                .filter(a -> filteredDriveIds.contains(a.getPlacementDriveId()))
                .toList();

        long registeredStudents = filteredStudents.size();
        long eligibleStudents = filteredStudents.stream()
                .filter(s -> s.getApprovalStatus() == ProfileApprovalStatus.APPROVED)
                .count();

        Set<UUID> placedStudentIds = filteredApplications.stream()
                .filter(a -> a.getStatus() == ApplicationStatus.SELECTED)
                .map(Application::getStudentProfileId)
                .collect(Collectors.toSet());

        long placedStudents = placedStudentIds.size();
        long notPlacedStudents = Math.max(0, registeredStudents - placedStudents);
        long denominator = eligibleStudents > 0 ? eligibleStudents : registeredStudents;
        double placementPercentage = denominator > 0
                ? round1((placedStudents * 100.0) / denominator)
                : 0.0;

        long totalCompanies = companyId != null
                ? (companyMap.containsKey(companyId) ? 1 : 0)
                : allCompanies.size();

        long activeDrives = filteredDrives.stream()
                .filter(d -> d.getStatus() == DriveStatus.PUBLISHED)
                .count();

        // Average package: prefer CTC of drives with SELECTED applications; fallback to filtered active/closed drives
        List<BigDecimal> selectedCtcs = filteredApplications.stream()
                .filter(a -> a.getStatus() == ApplicationStatus.SELECTED)
                .map(a -> driveMap.get(a.getPlacementDriveId()))
                .filter(Objects::nonNull)
                .map(PlacementDrive::getCtc)
                .filter(Objects::nonNull)
                .toList();

        List<BigDecimal> ctcSource = !selectedCtcs.isEmpty()
                ? selectedCtcs
                : filteredDrives.stream()
                .filter(d -> d.getStatus() == DriveStatus.PUBLISHED || d.getStatus() == DriveStatus.CLOSED)
                .map(PlacementDrive::getCtc)
                .filter(Objects::nonNull)
                .toList();

        BigDecimal averagePackage = BigDecimal.ZERO;
        if (!ctcSource.isEmpty()) {
            BigDecimal sum = ctcSource.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            averagePackage = sum.divide(BigDecimal.valueOf(ctcSource.size()), 2, RoundingMode.HALF_UP);
        }

        // 1. Placement Status Distribution
        Set<UUID> shortlistedStudentIds = filteredApplications.stream()
                .filter(a -> a.getStatus() == ApplicationStatus.SHORTLISTED || a.getStatus() == ApplicationStatus.INTERVIEW_SCHEDULED)
                .map(Application::getStudentProfileId)
                .filter(id -> !placedStudentIds.contains(id))
                .collect(Collectors.toSet());

        Set<UUID> appliedStudentIds = filteredApplications.stream()
                .filter(a -> a.getStatus() == ApplicationStatus.APPLIED || a.getStatus() == ApplicationStatus.UNDER_REVIEW)
                .map(Application::getStudentProfileId)
                .filter(id -> !placedStudentIds.contains(id) && !shortlistedStudentIds.contains(id))
                .collect(Collectors.toSet());

        long remainingNotPlaced = Math.max(0, registeredStudents - placedStudentIds.size() - shortlistedStudentIds.size() - appliedStudentIds.size());

        List<StatusDistributionItem> statusDistribution = List.of(
                StatusDistributionItem.builder().label("Placed").count(placedStudentIds.size()).build(),
                StatusDistributionItem.builder().label("Shortlisted / Interview").count(shortlistedStudentIds.size()).build(),
                StatusDistributionItem.builder().label("Applied / Under Review").count(appliedStudentIds.size()).build(),
                StatusDistributionItem.builder().label("Not Placed").count(remainingNotPlaced).build()
        );

        // 2. Course-wise Placement
        Map<String, List<StudentProfile>> studentsByCourse = filteredStudents.stream()
                .collect(Collectors.groupingBy(s -> (s.getCourse() == null || s.getCourse().isBlank()) ? "Unspecified" : s.getCourse().trim()));

        List<CoursePlacementItem> courseWisePlacement = studentsByCourse.entrySet().stream()
                .map(entry -> {
                    List<StudentProfile> group = entry.getValue();
                    long reg = group.size();
                    long elig = group.stream().filter(s -> s.getApprovalStatus() == ProfileApprovalStatus.APPROVED).count();
                    long placed = group.stream().filter(s -> placedStudentIds.contains(s.getId())).count();
                    double rate = reg > 0 ? round1((placed * 100.0) / reg) : 0.0;
                    return CoursePlacementItem.builder()
                            .course(entry.getKey())
                            .registered(reg)
                            .eligible(elig)
                            .placed(placed)
                            .placementRate(rate)
                            .build();
                })
                .sorted(Comparator.comparingLong(CoursePlacementItem::getRegistered).reversed())
                .toList();

        // 3. Academic Year-wise Placement Trend
        Map<String, List<StudentProfile>> studentsByYear = filteredStudents.stream()
                .collect(Collectors.groupingBy(s -> s.getGraduationYear() != null ? String.valueOf(s.getGraduationYear()) : "Unspecified"));

        List<YearTrendItem> academicYearTrend = studentsByYear.entrySet().stream()
                .map(entry -> {
                    List<StudentProfile> group = entry.getValue();
                    long reg = group.size();
                    long placed = group.stream().filter(s -> placedStudentIds.contains(s.getId())).count();
                    double rate = reg > 0 ? round1((placed * 100.0) / reg) : 0.0;
                    return YearTrendItem.builder()
                            .academicYear(entry.getKey())
                            .registered(reg)
                            .placed(placed)
                            .placementRate(rate)
                            .build();
                })
                .sorted(Comparator.comparing(YearTrendItem::getAcademicYear))
                .toList();

        // 4. Monthly Applications Trend
        Map<String, List<Application>> appsByMonth = filteredApplications.stream()
                .filter(a -> a.getAppliedAt() != null)
                .collect(Collectors.groupingBy(a -> a.getAppliedAt().format(MONTH_FORMAT)));

        List<MonthlyTrendItem> monthlyApplicationsTrend = appsByMonth.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> MonthlyTrendItem.builder()
                        .month(entry.getKey())
                        .applications(entry.getValue().size())
                        .selected(entry.getValue().stream().filter(a -> a.getStatus() == ApplicationStatus.SELECTED).count())
                        .build())
                .toList();

        // 5. Company-wise Recruitment
        Map<UUID, List<PlacementDrive>> drivesByCompany = filteredDrives.stream()
                .collect(Collectors.groupingBy(PlacementDrive::getCompanyId));

        Map<UUID, List<Application>> appsByCompany = new HashMap<>();
        for (Application app : filteredApplications) {
            PlacementDrive drive = driveMap.get(app.getPlacementDriveId());
            if (drive != null) {
                appsByCompany.computeIfAbsent(drive.getCompanyId(), k -> new ArrayList<>()).add(app);
            }
        }

        Set<UUID> companyIdsInScope = new HashSet<>(drivesByCompany.keySet());
        companyIdsInScope.addAll(appsByCompany.keySet());

        List<CompanyRecruitmentItem> companyWiseRecruitment = companyIdsInScope.stream()
                .map(cid -> {
                    Company c = companyMap.get(cid);
                    List<PlacementDrive> cDrives = drivesByCompany.getOrDefault(cid, List.of());
                    List<Application> cApps = appsByCompany.getOrDefault(cid, List.of());
                    long selected = cApps.stream().filter(a -> a.getStatus() == ApplicationStatus.SELECTED).count();
                    List<BigDecimal> ctcs = cDrives.stream().map(PlacementDrive::getCtc).filter(Objects::nonNull).toList();
                    BigDecimal avgCtc = BigDecimal.ZERO;
                    if (!ctcs.isEmpty()) {
                        avgCtc = ctcs.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                                .divide(BigDecimal.valueOf(ctcs.size()), 2, RoundingMode.HALF_UP);
                    }
                    return CompanyRecruitmentItem.builder()
                            .companyId(cid)
                            .companyName(c != null ? c.getCompanyName() : "Unknown Company")
                            .drivesCount(cDrives.size())
                            .applicationsCount(cApps.size())
                            .selectedCount(selected)
                            .avgCtc(avgCtc)
                            .build();
                })
                .sorted(Comparator.comparingLong(CompanyRecruitmentItem::getSelectedCount).reversed()
                        .thenComparingLong(CompanyRecruitmentItem::getApplicationsCount).reversed())
                .limit(10)
                .toList();

        // Filter Options (from unfiltered DB records)
        List<Short> availableYears = allStudents.stream()
                .map(StudentProfile::getGraduationYear)
                .filter(Objects::nonNull)
                .distinct()
                .sorted(Comparator.reverseOrder())
                .toList();

        List<String> availableCourses = allStudents.stream()
                .map(StudentProfile::getCourse)
                .filter(c -> c != null && !c.isBlank())
                .map(String::trim)
                .distinct()
                .sorted()
                .toList();

        List<CompanyOption> availableCompanies = allCompanies.stream()
                .sorted(Comparator.comparing(Company::getCompanyName, String.CASE_INSENSITIVE_ORDER))
                .map(c -> CompanyOption.builder().id(c.getId()).name(c.getCompanyName()).build())
                .toList();

        return OfficerAnalyticsResponse.builder()
                .registeredStudents(registeredStudents)
                .eligibleStudents(eligibleStudents)
                .placedStudents(placedStudents)
                .notPlacedStudents(notPlacedStudents)
                .placementPercentage(placementPercentage)
                .totalCompanies(totalCompanies)
                .activeDrives(activeDrives)
                .averagePackage(averagePackage)
                .placementStatusDistribution(statusDistribution)
                .courseWisePlacement(courseWisePlacement)
                .academicYearTrend(academicYearTrend)
                .monthlyApplicationsTrend(monthlyApplicationsTrend)
                .companyWiseRecruitment(companyWiseRecruitment)
                .filterOptions(FilterOptions.builder()
                        .academicYears(availableYears)
                        .courses(availableCourses)
                        .companies(availableCompanies)
                        .build())
                .demoData(false)
                .dataSource("LIVE_DATABASE")
                .generatedAt(LocalDateTime.now())
                .build();
    }

    public byte[] exportAnalyticsExcel(Short academicYear, String course, UUID companyId) throws IOException {
        OfficerAnalyticsResponse analytics = getAnalytics(academicYear, course, companyId);
        List<StudentProfile> allStudents = studentProfileRepository.findAll();
        List<Application> allApplications = applicationRepository.findAll();

        String normalizedCourse = (course != null && !course.isBlank()) ? course.trim() : null;
        List<StudentProfile> filteredStudents = allStudents.stream()
                .filter(s -> academicYear == null || academicYear.equals(s.getGraduationYear()))
                .filter(s -> normalizedCourse == null || (s.getCourse() != null && s.getCourse().equalsIgnoreCase(normalizedCourse)))
                .toList();

        Set<UUID> placedIds = allApplications.stream()
                .filter(a -> a.getStatus() == ApplicationStatus.SELECTED)
                .map(Application::getStudentProfileId)
                .collect(Collectors.toSet());

        Map<UUID, Long> appCounts = allApplications.stream()
                .collect(Collectors.groupingBy(Application::getStudentProfileId, Collectors.counting()));

        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.BROWN.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            // 1. Executive Summary
            Sheet summarySheet = workbook.createSheet("Executive Summary");
            createHeaderRow(summarySheet, headerStyle, "Metric", "Value", "Source");
            Object[][] summaryRows = {
                    {"Registered Students", analytics.getRegisteredStudents(), analytics.getDataSource()},
                    {"Eligible Students (Approved)", analytics.getEligibleStudents(), analytics.getDataSource()},
                    {"Placed Students", analytics.getPlacedStudents(), analytics.getDataSource()},
                    {"Not Placed Students", analytics.getNotPlacedStudents(), analytics.getDataSource()},
                    {"Placement Percentage (%)", analytics.getPlacementPercentage(), analytics.getDataSource()},
                    {"Total Companies", analytics.getTotalCompanies(), analytics.getDataSource()},
                    {"Active Placement Drives", analytics.getActiveDrives(), analytics.getDataSource()},
                    {"Average Package (LPA)", analytics.getAveragePackage().doubleValue(), analytics.getDataSource()},
                    {"Generated At", analytics.getGeneratedAt().toString(), "System"}
            };
            for (int i = 0; i < summaryRows.length; i++) {
                Row row = summarySheet.createRow(i + 1);
                row.createCell(0).setCellValue(String.valueOf(summaryRows[i][0]));
                Object val = summaryRows[i][1];
                if (val instanceof Number n) {
                    row.createCell(1).setCellValue(n.doubleValue());
                } else {
                    row.createCell(1).setCellValue(String.valueOf(val));
                }
                row.createCell(2).setCellValue(String.valueOf(summaryRows[i][2]));
            }
            autoSizeColumns(summarySheet, 3);

            // 2. Student Analytics
            Sheet studentSheet = workbook.createSheet("Student Analytics");
            createHeaderRow(studentSheet, headerStyle, "Full Name", "Course", "Graduation Year", "CGPA", "Approval Status", "Applications", "Placement Status");
            int sRowIdx = 1;
            for (StudentProfile s : filteredStudents) {
                Row row = studentSheet.createRow(sRowIdx++);
                row.createCell(0).setCellValue(s.getFullName() != null ? s.getFullName() : "");
                row.createCell(1).setCellValue(s.getCourse() != null ? s.getCourse() : "Unspecified");
                row.createCell(2).setCellValue(s.getGraduationYear() != null ? s.getGraduationYear().toString() : "N/A");
                row.createCell(3).setCellValue(s.getCgpa() != null ? s.getCgpa().doubleValue() : 0.0);
                row.createCell(4).setCellValue(s.getApprovalStatus() != null ? s.getApprovalStatus().name() : "N/A");
                row.createCell(5).setCellValue(appCounts.getOrDefault(s.getId(), 0L));
                row.createCell(6).setCellValue(placedIds.contains(s.getId()) ? "Placed" : "Not Placed");
            }
            autoSizeColumns(studentSheet, 7);

            // 3. Course Analytics
            Sheet courseSheet = workbook.createSheet("Course Analytics");
            createHeaderRow(courseSheet, headerStyle, "Course", "Registered", "Eligible", "Placed", "Placement Rate (%)");
            int cRowIdx = 1;
            for (CoursePlacementItem item : analytics.getCourseWisePlacement()) {
                Row row = courseSheet.createRow(cRowIdx++);
                row.createCell(0).setCellValue(item.getCourse());
                row.createCell(1).setCellValue(item.getRegistered());
                row.createCell(2).setCellValue(item.getEligible());
                row.createCell(3).setCellValue(item.getPlaced());
                row.createCell(4).setCellValue(item.getPlacementRate());
            }
            autoSizeColumns(courseSheet, 5);

            // 4. Company Analytics
            Sheet companySheet = workbook.createSheet("Company Analytics");
            createHeaderRow(companySheet, headerStyle, "Company Name", "Drives", "Applications", "Selected", "Avg CTC (LPA)");
            int compRowIdx = 1;
            for (CompanyRecruitmentItem item : analytics.getCompanyWiseRecruitment()) {
                Row row = companySheet.createRow(compRowIdx++);
                row.createCell(0).setCellValue(item.getCompanyName());
                row.createCell(1).setCellValue(item.getDrivesCount());
                row.createCell(2).setCellValue(item.getApplicationsCount());
                row.createCell(3).setCellValue(item.getSelectedCount());
                row.createCell(4).setCellValue(item.getAvgCtc() != null ? item.getAvgCtc().doubleValue() : 0.0);
            }
            autoSizeColumns(companySheet, 5);

            // 5. Academic Year Trends
            Sheet yearSheet = workbook.createSheet("Academic Year Trends");
            createHeaderRow(yearSheet, headerStyle, "Academic Year", "Registered", "Placed", "Placement Rate (%)");
            int yRowIdx = 1;
            for (YearTrendItem item : analytics.getAcademicYearTrend()) {
                Row row = yearSheet.createRow(yRowIdx++);
                row.createCell(0).setCellValue(item.getAcademicYear());
                row.createCell(1).setCellValue(item.getRegistered());
                row.createCell(2).setCellValue(item.getPlaced());
                row.createCell(3).setCellValue(item.getPlacementRate());
            }
            autoSizeColumns(yearSheet, 4);

            workbook.write(out);
            return out.toByteArray();
        }
    }

    private void createHeaderRow(Sheet sheet, CellStyle style, String... headers) {
        Row row = sheet.createRow(0);
        for (int i = 0; i < headers.length; i++) {
            Cell cell = row.createCell(i);
            cell.setCellValue(headers[i]);
            cell.setCellStyle(style);
        }
    }

    private void autoSizeColumns(Sheet sheet, int count) {
        for (int i = 0; i < count; i++) {
            sheet.autoSizeColumn(i);
        }
    }

    private double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
