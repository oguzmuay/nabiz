package com.caffeine.nabiz.service;

import com.caffeine.nabiz.exception.ReportConflictException;
import com.caffeine.nabiz.repository.ReportRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportCommandStore {

    private final ReportRepository reportRepository;

    public ReportCommandStore(ReportRepository reportRepository) {
        this.reportRepository = reportRepository;
    }

    @Transactional
    public CommandResult requestToday(String createdBy) {
        var activeId = reportRepository.findActiveTodayId();
        if (activeId.isPresent()) {
            return new CommandResult(activeId.get(), CommandDisposition.ACTIVE);
        }

        var completedId = reportRepository.findCurrentCompletedTodayId();
        if (completedId.isPresent()) {
            return new CommandResult(completedId.get(), CommandDisposition.COMPLETED);
        }

        long candidateId = reportRepository.nextReportId();
        if (reportRepository.insertInitialPending(candidateId, createdBy) == 1) {
            return new CommandResult(candidateId, CommandDisposition.CREATED);
        }
        return resolveConcurrentRequest();
    }

    @Transactional
    public CommandResult regenerate(long sourceReportId, String createdBy) {
        requireRegenerable(sourceReportId);
        var activeId = reportRepository.findActiveTodayId();
        if (activeId.isPresent()) {
            return new CommandResult(activeId.get(), CommandDisposition.ACTIVE);
        }

        long candidateId = reportRepository.nextReportId();
        if (reportRepository.insertRegeneratedPending(candidateId, sourceReportId, createdBy) == 1) {
            return new CommandResult(candidateId, CommandDisposition.CREATED);
        }

        activeId = reportRepository.findActiveTodayId();
        if (activeId.isPresent()) {
            return new CommandResult(activeId.get(), CommandDisposition.ACTIVE);
        }
        requireRegenerable(sourceReportId);
        throw new IllegalStateException("Rapor yeniden üretme isteği oluşturulamadı");
    }

    @Transactional(readOnly = true)
    public boolean isRegenerable(long reportId) {
        return reportRepository.isRegenerable(reportId);
    }

    private CommandResult resolveConcurrentRequest() {
        return reportRepository.findActiveTodayId()
                .map(id -> new CommandResult(id, CommandDisposition.ACTIVE))
                .or(() -> reportRepository.findCurrentCompletedTodayId()
                        .map(id -> new CommandResult(id, CommandDisposition.COMPLETED)))
                .orElseThrow(() -> new IllegalStateException("Rapor isteği oluşturulamadı"));
    }

    private void requireRegenerable(long sourceReportId) {
        if (!reportRepository.existsById(sourceReportId)) {
            throw new EntityNotFoundException("Rapor bulunamadı");
        }
        if (!reportRepository.isRegenerable(sourceReportId)) {
            throw new ReportConflictException(
                    "Yalnızca bugünün geçerli tamamlanmış raporu yeniden üretilebilir");
        }
    }

    public record CommandResult(long reportId, CommandDisposition disposition) {
    }

    public enum CommandDisposition {
        CREATED,
        ACTIVE,
        COMPLETED
    }
}
