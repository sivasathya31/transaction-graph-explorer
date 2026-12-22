package com.example.graph.model;

import com.example.graph.exception.InvalidRequestException;

import java.util.Arrays;
import java.util.Locale;

/** Transaction types accepted by the children-transactions filter. */
public enum TxnType {
    POS, ATM, TRANSFER, SALARY;

    public static TxnType parse(String value) {
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new InvalidRequestException("INVALID_TXN_TYPE",
                    "txnType '" + value + "' is not supported. Allowed values: " + Arrays.toString(values()));
        }
    }
}
