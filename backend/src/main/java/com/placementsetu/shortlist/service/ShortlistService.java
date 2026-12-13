package com.placementsetu.shortlist.service;

import com.placementsetu.common.enums.ShortlistStatus;
import com.placementsetu.shortlist.dto.ShortlistResponse;
import com.placementsetu.shortlist.dto.SubmitShortlistRequest;

import java.util.List;
import java.util.UUID;

public interface ShortlistService {

    List<ShortlistResponse> listCompanyShortlists(UUID companyUserId, ShortlistStatus status);

    ShortlistResponse getShortlist(UUID companyUserId, UUID driveId);

    ShortlistResponse addCandidate(UUID companyUserId, UUID driveId, UUID applicationId);

    ShortlistResponse removeCandidate(UUID companyUserId, UUID driveId, UUID applicationId);

    ShortlistResponse submitShortlist(UUID companyUserId, UUID driveId, SubmitShortlistRequest request);
}
