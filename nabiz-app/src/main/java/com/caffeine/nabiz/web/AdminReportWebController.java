package com.caffeine.nabiz.web;

import com.caffeine.nabiz.model.Report;
import com.caffeine.nabiz.security.AppUserPrincipal;
import com.caffeine.nabiz.service.ReportService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

// Admin rapor ekrani (Karar 15). /admin/** ile ADMIN'e kisitli. Rapor uretimi
// placeholder'dir (ReportService); liste/detay gercek satirlari gosterir ama
// kalemler henuz uretilmez.
@Controller
@RequestMapping("/admin")
public class AdminReportWebController {

    private final ReportService reportService;

    public AdminReportWebController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/reports")
    public String reports(Model model) {
        model.addAttribute("reports", reportService.listAll());
        return "admin/reports";
    }

    // Form post; CSRF token Thymeleaf ile gelir. Uretimden sonra detaya yonlendir.
    @PostMapping("/reports")
    public String create(@AuthenticationPrincipal AppUserPrincipal principal,
                         RedirectAttributes redirectAttributes) {
        Report report = reportService.generate(principal.getUsername());
        redirectAttributes.addFlashAttribute("created", true);
        return "redirect:/admin/reports/" + report.getId();
    }

    @GetMapping("/reports/{id}")
    public String detail(@PathVariable Long id, Model model) {
        Report report = reportService.find(id).orElse(null);
        model.addAttribute("report", report);
        return "admin/report-detail";
    }
}
