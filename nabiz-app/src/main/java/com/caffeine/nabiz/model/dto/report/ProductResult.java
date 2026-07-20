package com.caffeine.nabiz.model.dto.report;

import com.caffeine.nabiz.model.ReportItemStatus;

import java.math.BigDecimal;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;

public record ProductResult(
        ReportProductSummary summary,
        ReportItemStatus status,
        BigDecimal totalCost,
        BigDecimal margin,
        String errorCode,
        String errorMessage) {

    public static ProductResult success(ReportProductSummary summary,
                                        BigDecimal totalCost,
                                        BigDecimal margin) {
        return new ProductResult(summary, ReportItemStatus.SUCCESS, totalCost, margin, null, null);
    }

    public static ProductResult failed(ReportProductSummary summary, Throwable exception) {
        Throwable cause = unwrap(exception);
        boolean timeout = cause instanceof TimeoutException;
        String message = cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
        return new ProductResult(
                summary,
                timeout ? ReportItemStatus.TIMEOUT : ReportItemStatus.FAILED,
                null,
                null,
                timeout ? "TIMEOUT" : cause.getClass().getSimpleName(),
                abbreviate(message, 500));
    }

    private static Throwable unwrap(Throwable throwable) {
        Throwable current = throwable;
        while ((current instanceof CompletionException || current instanceof ExecutionException)
                && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    private static String abbreviate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
