package com.placementsetu.officer.service;

import com.placementsetu.common.enums.ShortlistStatus;
import com.placementsetu.officer.dto.ShortlistEmailSummaryDto;
import com.placementsetu.shortlist.dto.ShortlistResponse;

import java.util.List;
import java.util.UUID;

public interface OfficerShortlistService {

    List<ShortlistResponse> listShortlists(ShortlistStatus status);

    ShortlistResponse getShortlistDetails(UUID shortlistId);

    ShortlistResponse markUnderReview(UUID officerUserId, UUID shortlistId);

    ShortlistResponse requestRevision(UUID officerUserId, UUID shortlistId, String remarks);

    ShortlistResponse rejectShortlist(UUID officerUserId, UUID shortlistId, String remarks);

    ShortlistResponse sendInterviewInvitations(UUID officerUserId, UUID shortlistId);

    ShortlistEmailSummaryDto getEmailStatuses(UUID shortlistId);

    ShortlistEmailSummaryDto retryFailedEmails(UUID officerUserId, UUID shortlistId);
}
