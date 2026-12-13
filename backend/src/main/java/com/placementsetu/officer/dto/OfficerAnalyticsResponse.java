package com.placementsetu.officer.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OfficerAnalyticsResponse {

    private long registeredStudents;
    private long eligibleStudents;
    private long placedStudents;
    private long notPlacedStudents;
    private double placementPercentage;
    private long totalCompanies;
    private long activeDrives;
    private BigDecimal averagePackage;

    private List<StatusDistributionItem> placementStatusDistribution;
    private List<CoursePlacementItem> courseWisePlacement;
    private List<YearTrendItem> academicYearTrend;
    private List<MonthlyTrendItem> monthlyApplicationsTrend;
    private List<CompanyRecruitmentItem> companyWiseRecruitment;

    private FilterOptions filterOptions;
    private boolean demoData;
    private String dataSource;
    private LocalDateTime generatedAt;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StatusDistributionItem {
        private String label;
        private long count;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CoursePlacementItem {
        private String course;
        private long registered;
        private long eligible;
        private long placed;
        private double placementRate;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class YearTrendItem {
        private String academicYear;
        private long registered;
        private long placed;
        private double placementRate;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MonthlyTrendItem {
        private String month;
        private long applications;
        private long selected;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CompanyRecruitmentItem {
        private UUID companyId;
        private String companyName;
        private long drivesCount;
        private long applicationsCount;
        private long selectedCount;
        private BigDecimal avgCtc;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FilterOptions {
        private List<Short> academicYears;
        private List<String> courses;
        private List<CompanyOption> companies;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CompanyOption {
        private UUID id;
        private String name;
    }
}
