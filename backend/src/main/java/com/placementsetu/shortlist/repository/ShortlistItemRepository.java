package com.placementsetu.shortlist.repository;

import com.placementsetu.shortlist.entity.ShortlistItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ShortlistItemRepository extends JpaRepository<ShortlistItem, UUID> {
    List<ShortlistItem> findByShortlistId(UUID shortlistId);

    long countByShortlistId(UUID shortlistId);

    boolean existsByShortlistIdAndApplicationId(UUID shortlistId, UUID applicationId);

    Optional<ShortlistItem> findByShortlistIdAndApplicationId(UUID shortlistId, UUID applicationId);

    Optional<ShortlistItem> findByApplicationId(UUID applicationId);

    void deleteByShortlistIdAndApplicationId(UUID shortlistId, UUID applicationId);
}
