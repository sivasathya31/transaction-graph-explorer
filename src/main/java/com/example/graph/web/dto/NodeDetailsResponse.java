package com.example.graph.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.example.graph.model.NodeTransaction;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/** Response of GET /api/graph/nodes/{id}. */
public record NodeDetailsResponse(
        String id,
        @JsonInclude(JsonInclude.Include.ALWAYS) String parentId,
        String name,
        String accountNumber,
        int level,
        @JsonProperty("isRoot") boolean isRoot,
        @JsonProperty("isLeaf") boolean isLeaf,
        boolean parentMissing,
        List<NodeSummary> parentChain,
        List<NodeSummary> children,
        List<NodeTransaction> transactions,
        List<OwnedTransaction> nextLevelTransactions,
        int maxDepth,
        List<TreeNode> childrenTree,
        List<LevelAggregate> levelAggregates) {
}
