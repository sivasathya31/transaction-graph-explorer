package com.example.graph.exception;

import java.util.List;

/** Thrown when walking the graph runs into a cycle in the parentId links. */
public class GraphCycleException extends RuntimeException {

    private final List<String> cyclePath;

    public GraphCycleException(List<String> cyclePath) {
        super("Cycle detected in graph: " + String.join(" -> ", cyclePath));
        this.cyclePath = List.copyOf(cyclePath);
    }

    public List<String> getCyclePath() {
        return cyclePath;
    }
}
