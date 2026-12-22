package com.example.graph.web;

import com.example.graph.exception.GraphCycleException;
import com.example.graph.exception.InvalidRequestException;
import com.example.graph.exception.NodeNotFoundException;
import com.example.graph.web.dto.ApiError;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Map;

/** Turns exceptions into JSON error bodies with a stable error code. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(NodeNotFoundException.class)
    public ResponseEntity<ApiError> nodeNotFound(NodeNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ApiError("NODE_NOT_FOUND", e.getMessage()));
    }

    @ExceptionHandler(InvalidRequestException.class)
    public ResponseEntity<ApiError> invalidRequest(InvalidRequestException e) {
        return ResponseEntity.badRequest().body(new ApiError(e.getErrorCode(), e.getMessage()));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> typeMismatch(MethodArgumentTypeMismatchException e) {
        String expected = e.getRequiredType() == null ? "a valid value" : e.getRequiredType().getSimpleName();
        return ResponseEntity.badRequest().body(new ApiError("INVALID_PARAMETER",
                "Parameter '" + e.getName() + "' has invalid value '" + e.getValue() + "' (expected " + expected + ")"));
    }

    /**
     * A cycle is a data problem, not a client mistake, so it is reported as 500.
     * The cycle path is included so the data can be fixed.
     */
    @ExceptionHandler(GraphCycleException.class)
    public ResponseEntity<ApiError> cycle(GraphCycleException e) {
        log.error(e.getMessage());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiError(
                "GRAPH_CYCLE_DETECTED", e.getMessage(), Map.of("cycle", e.getCyclePath())));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiError> noRoute(NoResourceFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiError("NOT_FOUND", "No endpoint at /" + e.getResourcePath()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> unexpected(Exception e) {
        log.error("Unexpected error", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ApiError("INTERNAL_ERROR", "An unexpected error occurred"));
    }
}
