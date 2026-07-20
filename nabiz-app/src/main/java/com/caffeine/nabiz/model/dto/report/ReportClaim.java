package com.caffeine.nabiz.model.dto.report;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record ReportClaim(long reportId, LocalDate reportDate, Instant dataCutoffAt, UUID runToken) {
}
