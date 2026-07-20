package com.caffeine.nabiz.controller;

import com.caffeine.nabiz.model.dto.report.ReportDetailResponse;
import com.caffeine.nabiz.model.dto.report.ReportRow;
import com.caffeine.nabiz.model.dto.report.Submission;
import com.caffeine.nabiz.service.ReportService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
@RequestMapping("/api/admin/reports")
public class AdminReportController {

    private static final String API_ACTOR = "api";

    private final ReportService reportService;

    public AdminReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @PostMapping
    public ResponseEntity<ReportRow> createReport() {
        Submission submission = reportService.requestToday(API_ACTOR);
        ReportRow body = ReportRow.from(submission.report());
        ResponseEntity.BodyBuilder response = ResponseEntity
                .status(submission.accepted() ? HttpStatus.ACCEPTED : HttpStatus.OK);
        if (submission.accepted()) {
            response.location(URI.create("/api/admin/reports/" + body.id()));
        }
        return response.body(body);
    }

    @GetMapping("/{id}")
    public ReportDetailResponse report(@PathVariable long id) {
        return ReportDetailResponse.from(reportService.find(id));
    }
}
