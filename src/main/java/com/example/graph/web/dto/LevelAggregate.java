package com.example.graph.web.dto;

import java.util.Map;

/**
 * Totals for one level of the requested node's subtree.
 * level = absolute level in the graph, depth = distance from the requested node (0 = the node itself).
 * Amounts are grouped by currency so different currencies are never added together.
 */
public record LevelAggregate(
        int level,
        int depth,
        int nodeCount,
        int transactionCount,
        Map<String, AmountTotals> amountsByCurrency) {
}
