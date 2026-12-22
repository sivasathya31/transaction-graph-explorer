package com.example.graph.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.example.graph.model.GraphNode;

/** Short description of a node, used in parentChain and children lists. */
public record NodeSummary(
        String id,
        @JsonInclude(JsonInclude.Include.ALWAYS) String parentId,
        String name,
        String accountNumber,
        int level,
        int childCount,
        int transactionCount) {

    public static NodeSummary of(GraphNode node, int level, int childCount) {
        return new NodeSummary(node.id(), node.parentId(), node.name(), node.accountNumber(),
                level, childCount, node.transactions().size());
    }
}
