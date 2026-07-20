package com.caffeine.nabiz.ui.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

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
