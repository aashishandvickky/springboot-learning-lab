package com.learninglab.rewards.web;

import com.learninglab.rewards.service.BusinessRuleException;
import com.learninglab.rewards.service.NotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;
import java.util.stream.Collectors;

/**
 * ═══════════════════════════════════════════════════════════════════════
 * 📖 WHAT THIS IS — ONE place that turns exceptions into HTTP responses.
 *
 * @RestControllerAdvice = "this class watches EVERY controller". When any
 * controller/service throws, Spring looks here for a matching
 * @ExceptionHandler. Result: services throw meaningful exceptions and
 * know nothing about HTTP; controllers contain zero try/catch.
 * (Angular analogy: a global HttpInterceptor mapping errors, in reverse.)
 *
 * ProblemDetail = RFC 7807, the standard JSON error shape
 * ({"status":404,"detail":"Member 99 not found"}), built into Spring.
 *
 * THE STATUS-CODE CHEAT SHEET THIS FILE IMPLEMENTS:
 *   404 — the thing doesn't exist            (NotFoundException)
 *   422 — valid request, business said no    (BusinessRuleException)
 *   400 — malformed input, failed validation (MethodArgumentNotValid…)
 * ═══════════════════════════════════════════════════════════════════════
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(NotFoundException.class)
    ProblemDetail handleNotFound(NotFoundException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(BusinessRuleException.class)
    ProblemDetail handleBusinessRule(BusinessRuleException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
    }

    // Thrown by @Valid failures — we add a field→message map so API
    // callers know exactly which fields to fix.
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(
                        FieldError::getField,
                        fe -> fe.getDefaultMessage() == null ? "invalid" : fe.getDefaultMessage(),
                        (a, b) -> a));
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, "Validation failed");
        problem.setProperty("errors", fieldErrors);
        return problem;
    }
}
