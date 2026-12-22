package com.example.graph.exception;

/** The dataset itself is unusable (missing file, bad JSON, duplicate ids...). Fails startup. */
public class GraphDataException extends RuntimeException {

    public GraphDataException(String message) {
        super(message);
    }

    public GraphDataException(String message, Throwable cause) {
        super(message, cause);
    }
}
