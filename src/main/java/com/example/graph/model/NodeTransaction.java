package com.example.graph.model;

import java.math.BigDecimal;

/**
 * A single transaction that belongs to a graph node.
 * Amounts use BigDecimal so that sums are exact (no floating point drift).
 */
public record NodeTransaction(
        String txnId,
        String direction,
        String txnType,
        BigDecimal amount,
        String currency,
        String timestamp,
        String description) {
}
