package com.iris.nutrition.catalog;

import com.iris.nutrition.catalog.model.Food;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface FoodRepository extends JpaRepository<Food, UUID> {

    /**
     * Name search over shared reference foods plus the caller's own foods. A food
     * matches when the whole query appears in it, when every query word appears in
     * any order, or when it is fuzzily similar. The caller's foods rank first; then
     * real matches (phrase or all words) before fuzzy ones; then names starting
     * with the query; then by source, so adjustable dishes and plain USDA
     * ingredients come before Indian Nutrient Databank recipes; then phrase,
     * similarity and the shorter (more generic) name.
     * {@code q} must already be normalised ({@link SearchNormalizer}); {@code likePattern}
     * is {@code q} with LIKE wildcards escaped.
     */
    @Query(value = """
            SELECT * FROM foods f
            WHERE (f.owner_user_id IS NULL OR f.owner_user_id = :userId)
              AND (f.search_text LIKE '%' || :likePattern || '%'
                   OR NOT EXISTS (SELECT 1 FROM unnest(string_to_array(:q, ' ')) AS t(word)
                                  WHERE f.search_text NOT LIKE '%' || t.word || '%')
                   OR word_similarity(:q, f.search_text) > 0.6)
            ORDER BY (f.owner_user_id IS NOT NULL) DESC,
                     (f.search_text LIKE '%' || :likePattern || '%'
                      OR NOT EXISTS (SELECT 1 FROM unnest(string_to_array(:q, ' ')) AS t(word)
                                     WHERE f.search_text NOT LIKE '%' || t.word || '%')) DESC,
                     (f.search_text LIKE :likePattern || '%') DESC,
                     CASE f.source WHEN 'dish' THEN 0 WHEN 'core' THEN 1 ELSE 2 END,
                     (f.search_text LIKE '%' || :likePattern || '%') DESC,
                     word_similarity(:q, f.search_text) DESC,
                     length(f.name) ASC
            LIMIT :limit
            """, nativeQuery = true)
    List<Food> search(@Param("userId") UUID userId,
                      @Param("q") String q,
                      @Param("likePattern") String likePattern,
                      @Param("limit") int limit);

    List<Food> findByOwnerUserIdOrderByNameAsc(UUID ownerUserId);

    Optional<Food> findByIdAndOwnerUserId(UUID id, UUID ownerUserId);

    Optional<Food> findBySourceAndSourceCode(String source, String sourceCode);

    long countBySource(String source);

    List<Food> findBySource(String source);
}
