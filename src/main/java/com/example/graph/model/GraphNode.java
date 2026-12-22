package com.example.graph.model;

import java.util.List;

/**
 * A node in the transaction graph. The hierarchy is defined by {@code parentId}.
 */
public record GraphNode(
        String id,
        String parentId,
        String name,
        String accountNumber,
        List<NodeTransaction> transactions) {

    public GraphNode {
        transactions = transactions == null ? List.of() : List.copyOf(transactions);
    }
}
