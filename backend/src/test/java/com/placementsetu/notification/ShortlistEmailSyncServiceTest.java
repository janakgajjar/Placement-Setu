package com.placementsetu.notification;

import com.placementsetu.common.enums.ShortlistStatus;
import com.placementsetu.notification.entity.EmailOutbox;
import com.placementsetu.notification.repository.EmailOutboxRepository;
import com.placementsetu.notification.service.EmailAgentService;
import com.placementsetu.notification.service.ShortlistEmailSyncService;
import com.placementsetu.shortlist.entity.Shortlist;
import com.placementsetu.shortlist.repository.ShortlistRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ShortlistEmailSyncServiceTest {

    @Mock private ShortlistRepository shortlistRepository;
    @Mock private EmailOutboxRepository emailOutboxRepository;

    @InjectMocks
    private ShortlistEmailSyncService syncService;

    @Test
    @DisplayName("SKIPPED emails never produce EMAIL_SENT — result is EMAIL_PARTIALLY_SENT")
    void testSkippedProducesPartiallySent() {
        UUID shortlistId = UUID.randomUUID();
        Shortlist shortlist = Shortlist.builder().id(shortlistId).status(ShortlistStatus.EMAIL_SENDING).build();

        when(shortlistRepository.findByIdForUpdate(shortlistId)).thenReturn(Optional.of(shortlist));
        when(emailOutboxRepository.findByShortlistIdOrderByCreatedAtAsc(shortlistId)).thenReturn(List.of(
                EmailOutbox.builder().status("SENT").build(),
                EmailOutbox.builder().status("SKIPPED").build()
        ));

        syncService.syncShortlistEmailStatus(shortlistId);

        verify(shortlistRepository).findByIdForUpdate(shortlistId);
        assertEquals(ShortlistStatus.EMAIL_PARTIALLY_SENT, shortlist.getStatus());
        verify(shortlistRepository).save(shortlist);
    }

    @Test
    @DisplayName("Mixed SENT and FAILED produces EMAIL_PARTIALLY_SENT")
    void testMixedSentAndFailedProducesPartiallySent() {
        UUID shortlistId = UUID.randomUUID();
        Shortlist shortlist = Shortlist.builder().id(shortlistId).status(ShortlistStatus.EMAIL_SENDING).build();

        when(shortlistRepository.findByIdForUpdate(shortlistId)).thenReturn(Optional.of(shortlist));
        when(emailOutboxRepository.findByShortlistIdOrderByCreatedAtAsc(shortlistId)).thenReturn(List.of(
                EmailOutbox.builder().status("SENT").build(),
                EmailOutbox.builder().status("FAILED").build()
        ));

        syncService.syncShortlistEmailStatus(shortlistId);

        assertEquals(ShortlistStatus.EMAIL_PARTIALLY_SENT, shortlist.getStatus());
    }

    @Test
    @DisplayName("100% SENT produces EMAIL_SENT")
    void testAllSentProducesEmailSent() {
        UUID shortlistId = UUID.randomUUID();
        Shortlist shortlist = Shortlist.builder().id(shortlistId).status(ShortlistStatus.EMAIL_SENDING).build();

        when(shortlistRepository.findByIdForUpdate(shortlistId)).thenReturn(Optional.of(shortlist));
        when(emailOutboxRepository.findByShortlistIdOrderByCreatedAtAsc(shortlistId)).thenReturn(List.of(
                EmailOutbox.builder().status("SENT").build(),
                EmailOutbox.builder().status("SENT").build()
        ));

        syncService.syncShortlistEmailStatus(shortlistId);

        assertEquals(ShortlistStatus.EMAIL_SENT, shortlist.getStatus());
    }

    @Test
    @DisplayName("EmailAgentService skips duplicate enqueue for same deterministic idempotency key")
    void testDeterministicIdempotencyPreventsDuplicates() {
        EmailAgentService agentService = new EmailAgentService(emailOutboxRepository);
        String key = "INTERVIEW_INVITE:" + UUID.randomUUID() + ":" + UUID.randomUUID();

        when(emailOutboxRepository.existsByRecipientEmailAndIdempotencyKey("student@vidyapith.edu", key)).thenReturn(true);

        agentService.enqueueShortlistEmail("student@vidyapith.edu", UUID.randomUUID(), "Subject", "Text", "<p>Html</p>", UUID.randomUUID(), UUID.randomUUID(), key);

        verify(emailOutboxRepository, never()).save(any());
    }
}
