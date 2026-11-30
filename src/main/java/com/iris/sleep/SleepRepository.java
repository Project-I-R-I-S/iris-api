package com.iris.sleep;

import com.iris.common.repository.UserScopedRepository;
import com.iris.sleep.model.SleepEntry;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SleepRepository extends UserScopedRepository<SleepEntry, UUID> {

    /** Sessions whose wake-up time falls in [from, to), newest first. A night belongs to the day you wake up. */
    @Query("""
            select s from SleepEntry s
            where s.userId = :userId and s.wokeAt >= :from and s.wokeAt < :to
            order by s.wokeAt desc
            """)
    List<SleepEntry> findForUserInRange(
            @Param("userId") UUID userId, @Param("from") Instant from, @Param("to") Instant to);

    Optional<SleepEntry> findFirstByUserIdOrderByWokeAtDesc(UUID userId);
}
