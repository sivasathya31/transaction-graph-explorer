package com.example.graph.web.dto;

import java.util.List;

/**
 * One node in the depth-limited childrenTree.
 * {@code truncated} is true when the node has children that were cut off by maxDepth.
 */
public record TreeNode(
        String id,
        String name,
        String accountNumber,
        int level,
        int transactionCount,
        boolean truncated,
        List<TreeNode> children) {
}
