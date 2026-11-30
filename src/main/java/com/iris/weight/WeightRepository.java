package com.iris.weight;

import com.iris.common.repository.UserScopedRepository;
import com.iris.weight.model.WeightEntry;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface WeightRepository extends UserScopedRepository<WeightEntry, UUID> {

    /** Entries in the half-open range [from, to), newest first. */
    @Query("""
            select w from WeightEntry w
            where w.userId = :userId and w.recordedAt >= :from and w.recordedAt < :to
            order by w.recordedAt desc
            """)
    List<WeightEntry> findForUserInRange(
            @Param("userId") UUID userId, @Param("from") Instant from, @Param("to") Instant to);

    Optional<WeightEntry> findFirstByUserIdOrderByRecordedAtDesc(UUID userId);
}
