package com.placementsetu.notification.service;

import com.placementsetu.common.enums.ShortlistStatus;
import com.placementsetu.notification.entity.EmailOutbox;
import com.placementsetu.notification.repository.EmailOutboxRepository;
import com.placementsetu.shortlist.entity.Shortlist;
import com.placementsetu.shortlist.repository.ShortlistRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Concurrency-safe synchronizer that recalculates a Shortlist's aggregate email delivery status
 * from its correlated EmailOutbox records under a PostgreSQL pessimistic write lock.
 *
 * Rules:
 * - Any PENDING record -> EMAIL_SENDING
 * - Zero PENDING and (any FAILED or any SKIPPED) -> EMAIL_PARTIALLY_SENT
 * - Zero PENDING, zero FAILED, zero SKIPPED, and total > 0 (100% SENT) -> EMAIL_SENT
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ShortlistEmailSyncService {

    private final ShortlistRepository shortlistRepository;
    private final EmailOutboxRepository emailOutboxRepository;

    @Transactional(propagation = Propagation.REQUIRED)
    public void syncShortlistEmailStatus(UUID shortlistId) {
        if (shortlistId == null) {
            return;
        }

        Shortlist shortlist = shortlistRepository.findByIdForUpdate(shortlistId).orElse(null);
        if (shortlist == null) {
            return;
        }

        // Only synchronize while shortlist is in an active or partially-sent email state
        if (shortlist.getStatus() != ShortlistStatus.EMAIL_SENDING
                && shortlist.getStatus() != ShortlistStatus.EMAIL_PARTIALLY_SENT
                && shortlist.getStatus() != ShortlistStatus.EMAIL_SENT) {
            return;
        }

        List<EmailOutbox> records = emailOutboxRepository.findByShortlistIdOrderByCreatedAtAsc(shortlistId);
        if (records.isEmpty()) {
            return;
        }

        long pendingCount = 0;
        long sentCount = 0;
        long failedCount = 0;
        long skippedCount = 0;

        for (EmailOutbox record : records) {
            String st = record.getStatus();
            if ("PENDING".equalsIgnoreCase(st)) {
                pendingCount++;
            } else if ("SENT".equalsIgnoreCase(st)) {
                sentCount++;
            } else if ("FAILED".equalsIgnoreCase(st)) {
                failedCount++;
            } else if ("SKIPPED".equalsIgnoreCase(st)) {
                skippedCount++;
            }
        }

        ShortlistStatus targetStatus;
        if (pendingCount > 0) {
            targetStatus = ShortlistStatus.EMAIL_SENDING;
        } else if (failedCount > 0 || skippedCount > 0 || sentCount < records.size()) {
            targetStatus = ShortlistStatus.EMAIL_PARTIALLY_SENT;
        } else {
            targetStatus = ShortlistStatus.EMAIL_SENT;
        }

        if (shortlist.getStatus() != targetStatus) {
            log.info("Updating shortlist [{}] status from {} to {} (total={}, sent={}, pending={}, failed={}, skipped={})",
                    shortlistId, shortlist.getStatus(), targetStatus, records.size(), sentCount, pendingCount, failedCount, skippedCount);
            shortlist.setStatus(targetStatus);
            shortlistRepository.save(shortlist);
        }
    }
}
