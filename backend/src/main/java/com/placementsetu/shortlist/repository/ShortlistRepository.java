package com.placementsetu.shortlist.repository;

import com.placementsetu.common.enums.ShortlistStatus;
import com.placementsetu.shortlist.entity.Shortlist;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ShortlistRepository extends JpaRepository<Shortlist, UUID> {
    Optional<Shortlist> findByPlacementDriveId(UUID placementDriveId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Shortlist s WHERE s.id = :id")
    Optional<Shortlist> findByIdForUpdate(@Param("id") UUID id);

    List<Shortlist> findByStatusOrderByUpdatedAtDesc(ShortlistStatus status);

    List<Shortlist> findByStatusNotOrderByUpdatedAtDesc(ShortlistStatus status);
}
