package com.example.graph.index;

import com.example.graph.exception.GraphDataException;
import com.example.graph.model.GraphNode;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * Immutable in-memory index over all graph nodes.
 * <ul>
 *   <li>{@code nodeById} - O(log n) lookup by node id; iterates in natural id order (N2 before N10)</li>
 *   <li>{@code childrenByParentId} - O(1) lookup of direct children, sorted by id</li>
 * </ul>
 * Built once at startup; safe to share between request threads because nothing changes afterwards.
 */
public final class GraphIndex {

    private final Map<String, GraphNode> nodeById;
    private final Map<String, List<GraphNode>> childrenByParentId;

    public GraphIndex(Collection<GraphNode> nodes) {
        Map<String, GraphNode> byId = new TreeMap<>(NodeIdComparator.INSTANCE);
        for (GraphNode node : nodes) {
            if (node == null || node.id() == null || node.id().isBlank()) {
                throw new GraphDataException("Every node must have a non-blank id");
            }
            if (byId.putIfAbsent(node.id(), node) != null) {
                throw new GraphDataException("Duplicate node id: " + node.id());
            }
        }

        Map<String, List<GraphNode>> children = new HashMap<>();
        for (GraphNode node : byId.values()) { // values are already in id order
            if (node.parentId() != null) {
                children.computeIfAbsent(node.parentId(), k -> new ArrayList<>()).add(node);
            }
        }
        children.replaceAll((k, v) -> List.copyOf(v));

        this.nodeById = Collections.unmodifiableMap(byId);
        this.childrenByParentId = Map.copyOf(children);
    }

    public Optional<GraphNode> findById(String id) {
        return Optional.ofNullable(id).map(nodeById::get);
    }

    /** Direct children of the given node, sorted by id. Empty if none. */
    public List<GraphNode> childrenOf(String id) {
        return childrenByParentId.getOrDefault(id, List.of());
    }

    public Collection<GraphNode> allNodes() {
        return nodeById.values();
    }

    public int size() {
        return nodeById.size();
    }

    /** Nodes whose parentId is set but points to a node that is not in the dataset. */
    public List<GraphNode> orphans() {
        return nodeById.values().stream()
                .filter(n -> n.parentId() != null && !nodeById.containsKey(n.parentId()))
                .toList();
    }

    /**
     * Finds every distinct cycle in the parentId links. Used at startup to warn about bad data;
     * request handling detects cycles on its own while walking the graph.
     * Each node is fully resolved once, so this is O(n) overall.
     */
    public List<List<String>> findCycles() {
        Set<String> resolved = new HashSet<>();
        List<List<String>> cycles = new ArrayList<>();
        for (String start : nodeById.keySet()) {
            LinkedHashSet<String> path = new LinkedHashSet<>();
            String current = start;
            while (current != null && nodeById.containsKey(current) && !resolved.contains(current)) {
                if (!path.add(current)) {
                    List<String> walk = new ArrayList<>(path);
                    List<String> cycle = new ArrayList<>(walk.subList(walk.indexOf(current), walk.size()));
                    cycle.add(current);
                    cycles.add(cycle);
                    break;
                }
                current = nodeById.get(current).parentId();
            }
            resolved.addAll(path);
        }
        return cycles;
    }
}
