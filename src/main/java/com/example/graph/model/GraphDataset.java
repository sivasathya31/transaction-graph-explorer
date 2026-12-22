package com.example.graph.model;

import java.util.List;

/** Root object of the JSON file: {@code { "nodes": [ ... ] }}. */
public record GraphDataset(List<GraphNode> nodes) {

    public GraphDataset {
        nodes = nodes == null ? List.of() : List.copyOf(nodes);
    }
}
