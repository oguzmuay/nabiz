package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.model.entity.Outbox;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface OutboxRepository extends JpaRepository<Outbox, Long> {

    @Query(value = """
            SELECT * FROM outbox
            WHERE published_at IS NULL
            ORDER BY id
            LIMIT :limit
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<Outbox> findUnpublishedBatch(@Param("limit") int limit);

    @Modifying
    @Query(value = "UPDATE outbox SET published_at = CURRENT_TIMESTAMP WHERE id = :id",
            nativeQuery = true)
    void markPublished(@Param("id") Long id);
}
