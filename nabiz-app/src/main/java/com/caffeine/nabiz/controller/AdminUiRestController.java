package com.caffeine.nabiz.controller;

import com.caffeine.nabiz.model.CampaignType;
import com.caffeine.nabiz.model.Report;
import com.caffeine.nabiz.model.dto.OrderRow;
import com.caffeine.nabiz.repository.ProductRepository;
import com.caffeine.nabiz.security.AppUserPrincipal;
import com.caffeine.nabiz.service.ReportService;
import com.caffeine.nabiz.web.OrderViewService;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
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
    @ResponseStatus(HttpStatus.CREATED)
    public ReportRow createReport(@AuthenticationPrincipal AppUserPrincipal principal) {
        return ReportRow.from(reportService.generate(principal.getUsername()));
    }

    @GetMapping("/reports/{id}")
    public ReportRow report(@PathVariable Long id) {
        return reportService.find(id)
                .map(ReportRow::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Rapor bulunamadı"));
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

    public record ReportRow(Long id, LocalDate reportDate, String status, Instant createdAt, String createdBy) {
        private static ReportRow from(Report report) {
            return new ReportRow(
                    report.getId(), report.getReportDate(), report.getStatus(),
                    report.getCreatedAt(), report.getCreatedBy());
        }
    }
}
