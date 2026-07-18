package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.model.Report;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

// Rapor listesi/detayi (demo placeholder - Karar 15). Kalem sorgulari gercek F7
// (report_item) gelince eklenecek.
public interface ReportRepository extends JpaRepository<Report, Long> {

    List<Report> findAllByOrderByCreatedAtDesc();
}
