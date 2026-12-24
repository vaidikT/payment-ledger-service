package io.github.vaidikt.ledger.outbox;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OutboxRepository extends JpaRepository<OutboxEvent, UUID> {

    /**
     * Claims the oldest unpublished events.
     * <p>
     * {@code FOR UPDATE SKIP LOCKED} lets several service instances run the relay at once:
     * each one locks a different batch instead of waiting on, or double-publishing, the same rows.
     */
    @Query(nativeQuery = true, value = """
            select *
            from outbox_events
            where published_at is null
            order by created_at
            limit :limit
            for update skip locked
            """)
    List<OutboxEvent> lockNextBatch(@Param("limit") int limit);

    long countByPublishedAtIsNull();
}
