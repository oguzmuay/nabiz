package com.caffeine.nabiz.controller;

import com.caffeine.nabiz.model.CampaignType;
import com.caffeine.nabiz.model.dto.campaign.CampaignOptionsResponse;
import com.caffeine.nabiz.model.dto.campaign.CampaignTypeOption;
import com.caffeine.nabiz.model.dto.order.OrderRow;
import com.caffeine.nabiz.model.dto.product.ProductOption;
import com.caffeine.nabiz.model.dto.report.ReportDetailResponse;
import com.caffeine.nabiz.model.dto.report.ReportRow;
import com.caffeine.nabiz.repository.ProductRepository;
import com.caffeine.nabiz.security.AppUserPrincipal;
import com.caffeine.nabiz.service.ReportService;
import com.caffeine.nabiz.model.dto.report.Submission;
import com.caffeine.nabiz.web.OrderViewService;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.Arrays;
import java.util.List;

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
        Submission submission = reportService.requestToday(principal.getUsername());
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

    private ResponseEntity<ReportRow> submissionResponse(Submission submission) {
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
}
