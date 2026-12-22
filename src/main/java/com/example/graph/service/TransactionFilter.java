package com.example.graph.service;

import com.example.graph.exception.InvalidRequestException;
import com.example.graph.model.Direction;
import com.example.graph.model.NodeTransaction;
import com.example.graph.model.TxnType;

import java.math.BigDecimal;

/** Optional filters for child-node transactions. A null field means "no filter". */
public record TransactionFilter(BigDecimal minAmount, BigDecimal maxAmount, TxnType txnType, Direction direction) {

    public static final TransactionFilter NONE = new TransactionFilter(null, null, null, null);

    public TransactionFilter {
        if (minAmount != null && minAmount.signum() < 0) {
            throw new InvalidRequestException("INVALID_AMOUNT_RANGE", "minAmount must not be negative");
        }
        if (maxAmount != null && maxAmount.signum() < 0) {
            throw new InvalidRequestException("INVALID_AMOUNT_RANGE", "maxAmount must not be negative");
        }
        if (minAmount != null && maxAmount != null && minAmount.compareTo(maxAmount) > 0) {
            throw new InvalidRequestException("INVALID_AMOUNT_RANGE",
                    "minAmount (" + minAmount + ") must not be greater than maxAmount (" + maxAmount + ")");
        }
    }

    /** Bounds are inclusive; txnType and direction match case-insensitively. */
    public boolean matches(NodeTransaction t) {
        BigDecimal amount = t.amount();
        if (minAmount != null && (amount == null || amount.compareTo(minAmount) < 0)) {
            return false;
        }
        if (maxAmount != null && (amount == null || amount.compareTo(maxAmount) > 0)) {
            return false;
        }
        if (txnType != null && !txnType.name().equalsIgnoreCase(t.txnType())) {
            return false;
        }
        return direction == null || direction.name().equalsIgnoreCase(t.direction());
    }
}
