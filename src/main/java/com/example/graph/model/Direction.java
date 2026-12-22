package com.example.graph.model;

import com.example.graph.exception.InvalidRequestException;

import java.util.Arrays;
import java.util.Locale;

/** Direction of a transaction. */
public enum Direction {
    CREDIT, DEBIT;

    public static Direction parse(String value) {
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new InvalidRequestException("INVALID_DIRECTION",
                    "direction '" + value + "' is not supported. Allowed values: " + Arrays.toString(values()));
        }
    }
}
