package com.example.graph.web.dto;

import com.example.graph.model.GraphNode;
import com.example.graph.model.NodeTransaction;

import java.math.BigDecimal;

/** A transaction together with the node it belongs to (used for next-level transactions). */
public record OwnedTransaction(
        String nodeId,
        String txnId,
        String direction,
        String txnType,
        BigDecimal amount,
        String currency,
        String timestamp,
        String description) {

    public static OwnedTransaction of(GraphNode owner, NodeTransaction t) {
        return new OwnedTransaction(owner.id(), t.txnId(), t.direction(), t.txnType(), t.amount(),
                t.currency(), t.timestamp(), t.description());
    }
}
