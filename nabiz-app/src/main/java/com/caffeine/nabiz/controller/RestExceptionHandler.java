package com.caffeine.nabiz.controller;

import com.caffeine.nabiz.exception.CampaignNotActiveException;
import com.caffeine.nabiz.exception.InsufficientStockException;
import com.caffeine.nabiz.exception.ReportConflictException;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;

// REST ekranlari hata halinde HTML error sayfasi yerine tahmin edilebilir JSON alir.
@RestControllerAdvice(assignableTypes = {
        BasketController.class, CampaignController.class, AdminUiRestController.class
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

    public record ApiError(String message, List<String> errors) {
    }
}
