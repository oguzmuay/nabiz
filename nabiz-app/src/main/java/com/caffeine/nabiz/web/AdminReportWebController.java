package com.caffeine.nabiz.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

// Admin rapor ekrani (Karar 15). /admin/** ile ADMIN'e kisitli. Rapor uretimi
// placeholder'dir (ReportService); liste/detay gercek satirlari gosterir ama
// kalemler henuz uretilmez.
@Controller
@RequestMapping("/admin")
public class AdminReportWebController {

    @GetMapping("/reports")
    public String reports() {
        return "admin/reports";
    }

    @GetMapping("/reports/{id}")
    public String detail(@PathVariable Long id) {
        return "admin/report-detail";
    }
}
