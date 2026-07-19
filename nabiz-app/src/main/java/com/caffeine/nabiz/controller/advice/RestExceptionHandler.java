package com.caffeine.nabiz.controller.advice;

import com.caffeine.nabiz.controller.AdminUiRestController;
import com.caffeine.nabiz.controller.BasketController;
import com.caffeine.nabiz.controller.CampaignController;
import com.caffeine.nabiz.exception.CampaignNotActiveException;
import com.caffeine.nabiz.exception.InsufficientStockException;
import com.caffeine.nabiz.exception.ReportConflictException;
import com.caffeine.nabiz.model.dto.ApiError;
import com.caffeine.nabiz.model.dto.PricingValidationError;
import com.caffeine.nabiz.exception.PricingAdminConflictException;
import com.caffeine.nabiz.controller.PricingAdminController;
import com.caffeine.nabiz.model.dto.PricingAdminModels.ValidationIssue;
import com.caffeine.nabiz.exception.PricingAdminValidationException;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;

// REST ekranlari hata halinde HTML error sayfasi yerine tahmin edilebilir JSON alir.
@RestControllerAdvice(assignableTypes = {
        BasketController.class, CampaignController.class, AdminUiRestController.class,
        PricingAdminController.class
})
public class RestExceptionHandler {

    @ExceptionHandler({InsufficientStockException.class, CampaignNotActiveException.class})
    @ResponseStatus(HttpStatus.CONFLICT)
    public ApiError conflict(RuntimeException exception) {
        return new ApiError(exception.getMessage(), List.of());
    }

    @ExceptionHandler(ReportConflictException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ApiError reportConflict(ReportConflictException exception) {
        return new ApiError(exception.getMessage(), List.of());
    }

    @ExceptionHandler(PricingAdminConflictException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ApiError pricingConflict(PricingAdminConflictException exception) {
        return new ApiError(exception.getMessage(), List.of());
    }

    @ExceptionHandler(PricingAdminValidationException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
    public PricingValidationError pricingValidation(PricingAdminValidationException exception) {
        return new PricingValidationError(
                exception.getMessage(),
                exception.getIssues().stream().map(ValidationIssue::message).toList(),
                exception.getIssues());
    }

    @ExceptionHandler(EntityNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ApiError notFound(EntityNotFoundException exception) {
        return new ApiError(exception.getMessage(), List.of());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiError badRequest(IllegalArgumentException exception) {
        return new ApiError(exception.getMessage(), List.of());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiError validation(MethodArgumentNotValidException exception) {
        List<String> errors = exception.getBindingResult().getAllErrors().stream()
                .map(error -> error.getDefaultMessage())
                .toList();
        return new ApiError("Gönderilen alanları kontrol edin", errors);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiError unreadableMessage(HttpMessageNotReadableException exception) {
        return new ApiError("İstek gövdesi okunamadı; alan tiplerini kontrol edin", List.of());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiError invalidPathValue(MethodArgumentTypeMismatchException exception) {
        return new ApiError("Yol parametresi geçersiz: " + exception.getName(), List.of());
    }


}
