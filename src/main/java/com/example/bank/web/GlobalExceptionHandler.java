package com.example.bank.web;

import com.example.bank.AccountNotFoundException;
import com.example.bank.InsufficientFundsException;
import com.example.bank.web.dto.ErrorResponse;
import jakarta.persistence.OptimisticLockException;
import jakarta.validation.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(AccountNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(AccountNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ErrorResponse("ACCOUNT_NOT_FOUND", e.getMessage(), "accountNumber"));
    }

    @ExceptionHandler(InsufficientFundsException.class)
    public ResponseEntity<ErrorResponse> handleFunds(InsufficientFundsException e) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(new ErrorResponse("INSUFFICIENT_FUNDS", e.getMessage(), "amount"));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleBadArg(IllegalArgumentException e) {
        return ResponseEntity.badRequest()
                .body(new ErrorResponse("INVALID_AMOUNT", e.getMessage(), "amount"));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ErrorResponse> handleState(IllegalStateException e) {
        return ResponseEntity.badRequest()
                .body(new ErrorResponse("INVALID_STATE", e.getMessage(), null));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException e) {
        var fe = e.getBindingResult().getFieldError();
        return ResponseEntity.badRequest().body(new ErrorResponse(
                "VALIDATION_ERROR",
                fe != null ? fe.getDefaultMessage() : "Invalid request",
                fe != null ? fe.getField() : null));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handleConstraint(ConstraintViolationException e) {
        var first = e.getConstraintViolations().stream().findFirst();
        String msg = first.map(v -> v.getMessage()).orElse("Constraint violation");
        String field = first.map(v -> v.getPropertyPath().toString()).orElse(null);
        return ResponseEntity.badRequest().body(
                new ErrorResponse("VALIDATION_ERROR", msg, field));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissing(MissingServletRequestParameterException e) {
        return ResponseEntity.badRequest().body(new ErrorResponse(
                "MISSING_PARAM",
                "Required parameter: " + e.getParameterName(),
                e.getParameterName()));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleMismatch(MethodArgumentTypeMismatchException e) {
        return ResponseEntity.badRequest().body(new ErrorResponse(
                "INVALID_PARAM",
                "Invalid value for " + e.getName() + ": " + e.getValue(),
                e.getName()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadable(HttpMessageNotReadableException e) {
        return ResponseEntity.badRequest().body(new ErrorResponse(
                "VALIDATION_ERROR",
                "Malformed JSON request body",
                null));
    }

    /** Optimistic lock failure — @Version on AccountEntity detected concurrent write. */
    @ExceptionHandler({OptimisticLockException.class, ObjectOptimisticLockingFailureException.class})
    public ResponseEntity<ErrorResponse> handleOptimistic(Exception e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ErrorResponse(
                "CONCURRENT_MODIFICATION",
                "Account was modified by another request. Please retry.",
                null));
    }

    /** FK / unique constraint violations from MySQL. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleIntegrity(DataIntegrityViolationException e) {
        Throwable specific = e.getMostSpecificCause();
        String root = specific != null ? specific.getMessage() : e.getMessage();
        String code = "CONSTRAINT_VIOLATION";
        if (root != null) {
            if (root.contains("Duplicate entry")) code = "DUPLICATE_ENTRY";
            else if (root.contains("foreign key")) code = "FK_VIOLATION";
            else if (root.contains("Data too long")) code = "FIELD_TOO_LONG";
        }
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ErrorResponse(
                        code,
                        "Database rejected the change: " + (root == null ? e.getMessage() : root),
                        null));
    }
}
