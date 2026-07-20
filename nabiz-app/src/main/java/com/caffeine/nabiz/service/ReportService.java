package com.caffeine.nabiz.service;

import com.caffeine.nabiz.model.entity.Report;
import com.caffeine.nabiz.model.entity.ReportItem;
import com.caffeine.nabiz.model.ReportStatus;
import com.caffeine.nabiz.model.dto.report.CommandResult;
import com.caffeine.nabiz.model.dto.report.ReportDetail;
import com.caffeine.nabiz.model.dto.report.Submission;
import com.caffeine.nabiz.store.ReportCommandStore;
import com.caffeine.nabiz.repository.ReportItemRepository;
import com.caffeine.nabiz.repository.ReportRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ReportService {

    private final ReportRepository reportRepository;
    private final ReportItemRepository reportItemRepository;
    private final ReportCommandStore commandStore;

    public ReportService(ReportRepository reportRepository,
                         ReportItemRepository reportItemRepository,
                         ReportCommandStore commandStore) {
        this.reportRepository = reportRepository;
        this.reportItemRepository = reportItemRepository;
        this.commandStore = commandStore;
    }

    public Submission requestToday(String createdBy) {
        return loadSubmission(commandStore.requestToday(createdBy));
    }

    public Submission regenerate(long sourceReportId, String createdBy) {
        return loadSubmission(commandStore.regenerate(sourceReportId, createdBy));
    }

    @Transactional(readOnly = true)
    public List<Report> listAll() {
        return reportRepository.findAllByOrderByCreatedAtDesc();
    }

    @Transactional(readOnly = true)
    public ReportDetail find(long id) {
        Report report = reportRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Rapor bulunamadı"));
        List<ReportItem> items = report.getStatus() == ReportStatus.COMPLETED
                ? reportItemRepository.findAllByReportIdOrderByProductNameAsc(id)
                : List.of();
        return new ReportDetail(report, items, commandStore.isRegenerable(id));
    }

    private Submission loadSubmission(CommandResult commandResult) {
        Report report = reportRepository.findById(commandResult.reportId())
                .orElseThrow(() -> new IllegalStateException("Oluşturulan rapor okunamadı"));
        return new Submission(report, commandResult.disposition());
    }
}
