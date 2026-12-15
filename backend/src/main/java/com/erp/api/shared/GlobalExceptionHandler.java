package com.erp.api.shared;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(DomainException.class)
    public ResponseEntity<Map<String, Object>> handleDomain(DomainException ex) {
        return problem(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<Map<String, Object>> handleForbidden(ForbiddenException ex) {
        return problem(HttpStatus.FORBIDDEN, ex.getMessage() != null ? ex.getMessage() : "Not allowed for this scope");
    }

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNotFound(NotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> handleStatus(ResponseStatusException ex) {
        HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
        return problem(status != null ? status : HttpStatus.BAD_REQUEST, ex.getReason() != null ? ex.getReason() : ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, List<String>> errors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(err ->
                errors.computeIfAbsent(err.getField(), k -> new ArrayList<>()).add(err.getDefaultMessage()));
        ex.getBindingResult().getGlobalErrors().forEach(err ->
                errors.computeIfAbsent("", k -> new ArrayList<>()).add(err.getDefaultMessage()));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", 400);
        body.put("title", "One or more validation errors occurred.");
        body.put("errors", errors);
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> handleDbConstraint(DataIntegrityViolationException ex) {
        String msg = ex.getMostSpecificCause() != null ? ex.getMostSpecificCause().getMessage() : ex.getMessage();
        String lower = msg == null ? "" : msg.toLowerCase(Locale.ROOT);
        if (lower.contains("duplicate") || lower.contains("unique")) {
            return problem(HttpStatus.CONFLICT, "Duplicate value (" + extractConstraint(msg) + ")");
        }
        if (lower.contains("foreign key") || lower.contains("constraint")) {
            if (lower.contains("check")) {
                return problem(HttpStatus.BAD_REQUEST, "Value not allowed (" + extractConstraint(msg) + ")");
            }
            return problem(HttpStatus.BAD_REQUEST, "Referenced record not found or still in use (" + extractConstraint(msg) + ")");
        }
        return problem(HttpStatus.BAD_REQUEST, "Database constraint violation");
    }

    private static ResponseEntity<Map<String, Object>> problem(HttpStatus status, String title) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", status.value());
        body.put("title", title);
        return ResponseEntity.status(status).body(body);
    }

    private static String extractConstraint(String msg) {
        if (msg == null) return "constraint";
        int idx = msg.indexOf("constraint");
        if (idx >= 0) return msg.substring(idx, Math.min(msg.length(), idx + 80));
        return "constraint";
    }
}
