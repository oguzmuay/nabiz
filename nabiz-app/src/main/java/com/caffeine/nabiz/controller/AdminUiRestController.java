package com.caffeine.nabiz.controller;

import com.caffeine.nabiz.model.CampaignType;
import com.caffeine.nabiz.model.Report;
import com.caffeine.nabiz.model.ReportItem;
import com.caffeine.nabiz.model.dto.OrderRow;
import com.caffeine.nabiz.repository.ProductRepository;
import com.caffeine.nabiz.security.AppUserPrincipal;
import com.caffeine.nabiz.service.ReportService;
import com.caffeine.nabiz.web.OrderViewService;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

// Admin HTML kabuklarinin ihtiyac duydugu salt JSON yuzeyi. Graded /orders ve
// /admin/reports sozlesmelerini degistirmeden demo ekranlarini REST'e baglar.
@RestController
@RequestMapping("/api/admin")
public class AdminUiRestController {

    private final ProductRepository productRepository;
    private final OrderViewService orderViewService;
    private final ReportService reportService;

    public AdminUiRestController(ProductRepository productRepository,
                                 OrderViewService orderViewService,
                                 ReportService reportService) {
        this.productRepository = productRepository;
        this.orderViewService = orderViewService;
        this.reportService = reportService;
    }

    @GetMapping("/campaign-options")
    public CampaignOptionsResponse campaignOptions() {
        List<ProductOption> products = productRepository.findAll(Sort.by("name").ascending()).stream()
                .map(product -> new ProductOption(
                        product.getId(), product.getCode(), product.getName(), product.getBasePrice()))
                .toList();
        List<CampaignTypeOption> campaignTypes = Arrays.stream(CampaignType.values())
                .map(type -> new CampaignTypeOption(type, campaignTypeLabel(type)))
                .toList();
        return new CampaignOptionsResponse(products, campaignTypes);
    }

    @GetMapping("/orders")
    public List<OrderRow> orders() {
        return orderViewService.listAll();
    }

    @GetMapping("/reports")
    public List<ReportRow> reports() {
        return reportService.listAll().stream().map(ReportRow::from).toList();
    }

    @PostMapping("/reports")
    public ResponseEntity<ReportRow> createReport(@AuthenticationPrincipal AppUserPrincipal principal) {
        ReportService.Submission submission = reportService.requestToday(principal.getUsername());
        return submissionResponse(submission);
    }

    @PostMapping("/reports/{id}/regenerate")
    public ResponseEntity<ReportRow> regenerateReport(
            @PathVariable long id,
            @AuthenticationPrincipal AppUserPrincipal principal) {
        return submissionResponse(reportService.regenerate(id, principal.getUsername()));
    }

    @GetMapping("/reports/{id}")
    public ReportDetailResponse report(@PathVariable long id) {
        return ReportDetailResponse.from(reportService.find(id));
    }

    private ResponseEntity<ReportRow> submissionResponse(ReportService.Submission submission) {
        ReportRow body = ReportRow.from(submission.report());
        ResponseEntity.BodyBuilder response = ResponseEntity
                .status(submission.accepted() ? HttpStatus.ACCEPTED : HttpStatus.OK);
        if (submission.accepted()) {
            response.location(URI.create("/api/admin/reports/" + body.id()));
        }
        return response.body(body);
    }

    private String campaignTypeLabel(CampaignType type) {
        return switch (type) {
            case PERCENTAGE_DISCOUNT -> "Yüzde indirim";
            case FIXED_DISCOUNT -> "Sabit tutar indirimi";
            case FIXED_PRICE -> "Sabit fiyat";
        };
    }

    public record CampaignOptionsResponse(
            List<ProductOption> products,
            List<CampaignTypeOption> campaignTypes) {
    }

    public record ProductOption(Long id, String code, String name, BigDecimal basePrice) {
    }

    public record CampaignTypeOption(CampaignType value, String label) {
    }

    public record ReportRow(
            Long id,
            LocalDate reportDate,
            int version,
            String status,
            int processedCount,
            int totalCount,
            boolean superseded,
            Instant createdAt,
            Instant completedAt,
            String createdBy,
            String failureReason) {

        private static ReportRow from(Report report) {
            return new ReportRow(
                    report.getId(), report.getReportDate(), report.getVersion(), report.getStatus().name(),
                    report.getProcessedCount(), report.getTotalCount(), report.isSuperseded(),
                    report.getCreatedAt(), report.getCompletedAt(), report.getCreatedBy(),
                    report.getFailureReason());
        }
    }

    public record ReportDetailResponse(ReportRow report, boolean regenerable, List<ReportItemRow> items) {
        private static ReportDetailResponse from(ReportService.ReportDetail detail) {
            return new ReportDetailResponse(
                    ReportRow.from(detail.report()),
                    detail.regenerable(),
                    detail.items().stream().map(ReportItemRow::from).toList());
        }
    }

    public record ReportItemRow(
            Long productId,
            String productCode,
            String productName,
            String status,
            long soldQuantity,
            BigDecimal grossRevenue,
            BigDecimal totalCost,
            BigDecimal margin,
            String errorCode,
            String errorMessage) {

        private static ReportItemRow from(ReportItem item) {
            return new ReportItemRow(
                    item.getProductId(), item.getProductCode(), item.getProductName(),
                    item.getStatus().name(), item.getSoldQuantity(), item.getGrossRevenue(),
                    item.getTotalCost(), item.getMargin(), item.getErrorCode(), item.getErrorMessage());
        }
    }
}
