package com.caffeine.nabiz.service;

import com.caffeine.nabiz.model.Report;
import com.caffeine.nabiz.repository.ReportRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

// Rapor servisi — su an PLACEHOLDER (Karar 15). generate() yalnizca bir baslik
// satiri yazar; urun bazli satis/marj zenginlestirmesi YAPMAZ.
//
// TODO F7 (Karar 10/11): virtual-thread fan-out ile urun bazli ozet, kalem basi
// hata izolasyonu, <10sn timeout, 202 Accepted + resumable/heartbeat. O geldiginde
// bu metod async'e cevrilir ve report_item uretir.
@Service
public class ReportService {

    private final ReportRepository reportRepository;

    public ReportService(ReportRepository reportRepository) {
        this.reportRepository = reportRepository;
    }

    @Transactional
    public Report generate(String createdBy) {
        Report report = new Report();
        report.setReportDate(LocalDate.now());
        report.setStatus("PLACEHOLDER");
        report.setCreatedAt(Instant.now());
        report.setCreatedBy(createdBy);
        return reportRepository.save(report);
    }

    @Transactional(readOnly = true)
    public List<Report> listAll() {
        return reportRepository.findAllByOrderByCreatedAtDesc();
    }

    @Transactional(readOnly = true)
    public Optional<Report> find(Long id) {
        return reportRepository.findById(id);
    }
}
