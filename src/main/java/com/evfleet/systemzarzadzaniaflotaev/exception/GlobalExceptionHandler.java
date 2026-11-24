package com.evfleet.systemzarzadzaniaflotaev.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.HashMap;
import java.util.Map;

/** Zamienia wyjątki z kontrolerów na odpowiedzi HTTP. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * Zwraca błędy walidacji pól.
     *
     * @param ex wyjątek walidacji
     * @return odpowiedź 400 z błędami pól
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidationExceptions(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new HashMap<>();

        ex.getBindingResult().getAllErrors().forEach(error -> {
            String fieldName = ((FieldError) error).getField();
            String errorMessage = error.getDefaultMessage();
            errors.put(fieldName, errorMessage);
        });

        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errors);
    }

    /**
     * Zwraca komunikat o trasie niemożliwej do przejechania.
     *
     * @param ex wyjątek trasy
     * @return odpowiedź 400 z komunikatem
     */
    @ExceptionHandler(RouteNotFeasibleException.class)
    public ResponseEntity<String> handleRouteNotFeasible(RouteNotFeasibleException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ex.getMessage());
    }
}