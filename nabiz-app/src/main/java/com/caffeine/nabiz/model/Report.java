package com.caffeine.nabiz.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;

// Gun sonu rapor basligi (demo placeholder - Karar 15). Su an yalnizca basligi
// tutar; urun bazli kalemler (report_item) ve gercek zenginlestirme F7'de (Karar
// 10/11) eklenecek. status alani o yasam dongusu icin yer birakir; simdilik
// yalnizca PLACEHOLDER uretilir.
@Entity
@Getter
@Setter
public class Report {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "report_date", nullable = false)
    private LocalDate reportDate;

    // Enum degil String: placeholder asamasinda yasam dongusunu formalize etmemek
    // icin (SQL CHECK gecerli degerleri sinirlar). F7'de enum'a yukseltilebilir.
    @Column(nullable = false)
    private String status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "created_by", nullable = false)
    private String createdBy;

}
