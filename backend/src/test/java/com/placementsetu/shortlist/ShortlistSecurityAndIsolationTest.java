package com.placementsetu.shortlist;

import com.placementsetu.application.entity.Application;
import com.placementsetu.application.repository.ApplicationRepository;
import com.placementsetu.common.enums.UserRole;
import com.placementsetu.company.entity.Company;
import com.placementsetu.company.repository.CompanyRepository;
import com.placementsetu.officer.controller.OfficerShortlistController;
import com.placementsetu.officer.service.OfficerShortlistService;
import com.placementsetu.placement.entity.PlacementDrive;
import com.placementsetu.placement.repository.PlacementDriveRepository;
import com.placementsetu.resume.service.ResumeService;
import com.placementsetu.shortlist.controller.CompanyShortlistController;
import com.placementsetu.shortlist.service.ShortlistService;
import com.placementsetu.user.entity.User;
import com.placementsetu.user.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ShortlistSecurityAndIsolationTest {

    @Test
    @DisplayName("Controllers enforce strict role-based @PreAuthorize guards")
    void testControllerRoleAnnotations() {
        PreAuthorize companyAuth = CompanyShortlistController.class.getAnnotation(PreAuthorize.class);
        assertNotNull(companyAuth);
        assertEquals("hasRole('COMPANY')", companyAuth.value());

        PreAuthorize officerAuth = OfficerShortlistController.class.getAnnotation(PreAuthorize.class);
        assertNotNull(officerAuth);
        assertEquals("hasAnyRole('PLACEMENT_OFFICER', 'ADMIN')", officerAuth.value());
    }

    @Test
    @DisplayName("Company cannot download resume of an applicant from another company's drive")
    void testCrossCompanyResumeDownloadBlocked() {
        UserRepository userRepo = mock(UserRepository.class);
        ApplicationRepository appRepo = mock(ApplicationRepository.class);
        PlacementDriveRepository driveRepo = mock(PlacementDriveRepository.class);
        CompanyRepository companyRepo = mock(CompanyRepository.class);

        ResumeService resumeService = new ResumeService(
                null, null, null, null, null, userRepo, null, null, null, null, null, null, null,
                appRepo, driveRepo, companyRepo);

        UUID requesterId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();
        UUID driveId = UUID.randomUUID();

        when(userRepo.findById(requesterId)).thenReturn(Optional.of(User.builder().id(requesterId).role(UserRole.COMPANY).build()));
        when(appRepo.findById(appId)).thenReturn(Optional.of(Application.builder().id(appId).placementDriveId(driveId).build()));
        when(companyRepo.findByUserId(requesterId)).thenReturn(Optional.of(Company.builder().id(UUID.randomUUID()).userId(requesterId).build()));
        when(driveRepo.findById(driveId)).thenReturn(Optional.of(PlacementDrive.builder().id(driveId).companyId(UUID.randomUUID()).build()));

        assertThrows(AccessDeniedException.class, () -> resumeService.loadResumeForApplication(requesterId, appId));
    }

    @Test
    @DisplayName("Student role is denied from downloading another student's resume via application endpoint")
    void testStudentResumeApplicationDownloadDenied() {
        UserRepository userRepo = mock(UserRepository.class);
        ApplicationRepository appRepo = mock(ApplicationRepository.class);

        ResumeService resumeService = new ResumeService(
                null, null, null, null, null, userRepo, null, null, null, null, null, null, null,
                appRepo, null, null);

        UUID studentUserId = UUID.randomUUID();
        UUID appId = UUID.randomUUID();

        when(userRepo.findById(studentUserId)).thenReturn(Optional.of(User.builder().id(studentUserId).role(UserRole.STUDENT).build()));
        when(appRepo.findById(appId)).thenReturn(Optional.of(Application.builder().id(appId).placementDriveId(UUID.randomUUID()).build()));

        assertThrows(AccessDeniedException.class, () -> resumeService.loadResumeForApplication(studentUserId, appId));
    }
}
