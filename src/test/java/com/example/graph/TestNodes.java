package com.example.graph;

import com.example.graph.model.GraphNode;
import com.example.graph.model.NodeTransaction;

import java.math.BigDecimal;
import java.util.List;

/** Small helpers to build hand-made datasets in tests. */
public final class TestNodes {

    private TestNodes() {
    }

    public static GraphNode node(String id, String parentId, NodeTransaction... txns) {
        return new GraphNode(id, parentId, "Node " + id, "ACC-" + id, List.of(txns));
    }

    public static NodeTransaction txn(String id, String direction, String type, String amount) {
        return new NodeTransaction(id, direction, type, new BigDecimal(amount), "INR",
                "2025-01-01T10:00:00Z", type + " " + id);
    }
}
