package com.example.graph.web.dto;

import java.util.Map;

/** Error body, e.g. { "error": "NODE_NOT_FOUND", "message": "Graph node N999 does not exist" }. */
public record ApiError(String error, String message, Map<String, Object> details) {

    public ApiError(String error, String message) {
        this(error, message, null);
    }
}
