package com.placementsetu.shortlist.entity;

import com.placementsetu.common.enums.ShortlistStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.GenericGenerator;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Represents a single company shortlist submission for a placement drive,
 * including interview schedule details, officer review state, and email trigger audit.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "shortlists")
@EntityListeners(AuditingEntityListener.class)
public class Shortlist {

    @Id
    @GeneratedValue(generator = "UUID")
    @GenericGenerator(name = "UUID", strategy = "org.hibernate.id.UUIDGenerator")
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "placement_drive_id", nullable = false, unique = true)
    private UUID placementDriveId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    @Builder.Default
    private ShortlistStatus status = ShortlistStatus.DRAFT;

    @Column(name = "interview_date")
    private LocalDate interviewDate;

    @Column(name = "interview_time", length = 50)
    private String interviewTime;

    @Column(name = "interview_venue", length = 255)
    private String interviewVenue;

    @Column(name = "interview_instructions", columnDefinition = "TEXT")
    private String interviewInstructions;

    @Column(name = "submitted_at")
    private LocalDateTime submittedAt;

    @Column(name = "submitted_by")
    private UUID submittedBy;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @Column(name = "review_remarks", columnDefinition = "TEXT")
    private String reviewRemarks;

    @Column(name = "email_triggered_by")
    private UUID emailTriggeredBy;

    @Column(name = "email_triggered_at")
    private LocalDateTime emailTriggeredAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    @CreatedDate
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    @LastModifiedDate
    private LocalDateTime updatedAt;
}
