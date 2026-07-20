package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.model.entity.Report;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReportRepository extends JpaRepository<Report, Long> {

    List<Report> findAllByOrderByCreatedAtDesc();

    @Query(value = """
            SELECT id FROM report
            WHERE report_date = CURRENT_DATE AND status IN ('PENDING', 'RUNNING')
            ORDER BY version DESC LIMIT 1
            """, nativeQuery = true)
    Optional<Long> findActiveTodayId();

    @Query(value = """
            SELECT id FROM report
            WHERE report_date = CURRENT_DATE AND status = 'COMPLETED' AND superseded = FALSE
            ORDER BY version DESC LIMIT 1
            """, nativeQuery = true)
    Optional<Long> findCurrentCompletedTodayId();

    @Query(value = "SELECT CURRENT_TIMESTAMP", nativeQuery = true)
    Instant currentDatabaseTimestamp();

    @Query(value = "SELECT nextval(pg_get_serial_sequence('report', 'id'))", nativeQuery = true)
    long nextReportId();

    @Query(value = """
            SELECT EXISTS (
                SELECT 1 FROM report
                WHERE id = :reportId AND report_date = CURRENT_DATE
                  AND status = 'COMPLETED' AND superseded = FALSE
            )
            """, nativeQuery = true)
    boolean isRegenerable(@Param("reportId") long reportId);

    @Modifying
    @Query(value = """
            INSERT INTO report (
                id, report_date, status, created_at, created_by, version,
                processed_count, total_count, data_cutoff_at, superseded
            )
            SELECT :reportId, CURRENT_DATE, 'PENDING', CURRENT_TIMESTAMP, :createdBy,
                   COALESCE(MAX(report.version), 0) + 1, 0, 0, CURRENT_TIMESTAMP, FALSE
            FROM report
            WHERE report_date = CURRENT_DATE
            HAVING NOT EXISTS (
                SELECT 1 FROM report existing
                WHERE existing.report_date = CURRENT_DATE
                  AND (existing.status IN ('PENDING', 'RUNNING')
                       OR (existing.status = 'COMPLETED' AND existing.superseded = FALSE))
            )
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    int insertInitialPending(@Param("reportId") long reportId,
                             @Param("createdBy") String createdBy);

    @Modifying
    @Query(value = """
            INSERT INTO report (
                id, report_date, status, created_at, created_by, version,
                processed_count, total_count, data_cutoff_at, superseded
            )
            SELECT :reportId, CURRENT_DATE, 'PENDING', CURRENT_TIMESTAMP, :createdBy,
                   COALESCE(MAX(report.version), 0) + 1, 0, 0, CURRENT_TIMESTAMP, FALSE
            FROM report
            WHERE report_date = CURRENT_DATE
            HAVING NOT EXISTS (
                SELECT 1 FROM report active
                WHERE active.report_date = CURRENT_DATE
                  AND active.status IN ('PENDING', 'RUNNING')
            ) AND EXISTS (
                SELECT 1 FROM report source
                WHERE source.id = :sourceReportId AND source.report_date = CURRENT_DATE
                  AND source.status = 'COMPLETED' AND source.superseded = FALSE
            )
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    int insertRegeneratedPending(@Param("reportId") long reportId,
                                 @Param("sourceReportId") long sourceReportId,
                                 @Param("createdBy") String createdBy);

    @Query(value = """
            SELECT * FROM report
            WHERE status = 'PENDING'
            ORDER BY report_date, version
            LIMIT 1
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    Optional<Report> findNextPendingForUpdate();

    @Modifying
    @Query(value = """
            UPDATE report
            SET total_count = :totalCount,
                processed_count = (SELECT COUNT(*)::INTEGER FROM report_item WHERE report_id = report.id),
                heartbeat_at = CURRENT_TIMESTAMP
            WHERE id = :reportId AND status = 'RUNNING' AND run_token = :runToken
            """, nativeQuery = true)
    int initializeTotal(@Param("reportId") long reportId,
                        @Param("runToken") UUID runToken,
                        @Param("totalCount") int totalCount);

    @Modifying
    @Query(value = """
            UPDATE report
            SET processed_count = (SELECT COUNT(*)::INTEGER FROM report_item WHERE report_id = report.id),
                heartbeat_at = CURRENT_TIMESTAMP
            WHERE id = :reportId AND status = 'RUNNING' AND run_token = :runToken
            """, nativeQuery = true)
    int refreshProgress(@Param("reportId") long reportId,
                        @Param("runToken") UUID runToken);

    @Modifying
    @Query(value = """
            UPDATE report
            SET status = 'COMPLETED', completed_at = CURRENT_TIMESTAMP,
                heartbeat_at = CURRENT_TIMESTAMP, run_token = NULL
            WHERE id = :reportId AND status = 'RUNNING' AND run_token = :runToken
              AND processed_count = total_count
            """, nativeQuery = true)
    int completeIfOwned(@Param("reportId") long reportId,
                        @Param("runToken") UUID runToken);

    @Modifying
    @Query(value = """
            UPDATE report
            SET superseded = TRUE
            WHERE report_date = :reportDate AND status = 'COMPLETED'
              AND id <> :currentReportId AND superseded = FALSE
            """, nativeQuery = true)
    int supersedePreviousCompleted(@Param("reportDate") LocalDate reportDate,
                                   @Param("currentReportId") long currentReportId);

    @Modifying
    @Query(value = """
            UPDATE report
            SET status = 'FAILED', completed_at = CURRENT_TIMESTAMP,
                heartbeat_at = CURRENT_TIMESTAMP, run_token = NULL, failure_reason = :failureReason
            WHERE id = :reportId AND status = 'RUNNING' AND run_token = :runToken
            """, nativeQuery = true)
    int failIfOwned(@Param("reportId") long reportId,
                    @Param("runToken") UUID runToken,
                    @Param("failureReason") String failureReason);

    @Modifying
    @Query(value = """
            UPDATE report
            SET status = 'PENDING', heartbeat_at = NULL, run_token = NULL,
                failure_reason = 'Stale worker devralındı'
            WHERE status = 'RUNNING'
              AND heartbeat_at < CURRENT_TIMESTAMP - make_interval(secs => :staleSeconds)
            """, nativeQuery = true)
    int requeueStale(@Param("staleSeconds") long staleSeconds);
}
