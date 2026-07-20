package com.caffeine.nabiz.model.entity;

import com.caffeine.nabiz.model.ReportStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

// F7 rapor kaynagi ve dayanıklı job basligi (Karar 10/11). Urun sonuclari ayri
// report_item satirlarinda tutulur; bu entity yalniz yasam dongusunu tasir.
@Entity
@Getter
@Setter
public class Report extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "report_date", nullable = false)
    private LocalDate reportDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ReportStatus status;

    @Column(name = "created_by", nullable = false)
    private String createdBy;

    @Column(nullable = false)
    private int version;

    @Column(name = "processed_count", nullable = false)
    private int processedCount;

    @Column(name = "total_count", nullable = false)
    private int totalCount;

    @Column(name = "heartbeat_at")
    private Instant heartbeatAt;

    @Column(name = "data_cutoff_at", nullable = false)
    private Instant dataCutoffAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "failure_reason", length = 1000)
    private String failureReason;

    @Column(nullable = false)
    private boolean superseded;

    @Column(name = "run_token")
    private UUID runToken;
}
