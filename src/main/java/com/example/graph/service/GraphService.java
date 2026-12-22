package com.example.graph.service;

import com.example.graph.exception.GraphCycleException;
import com.example.graph.exception.InvalidRequestException;
import com.example.graph.exception.NodeNotFoundException;
import com.example.graph.index.GraphIndex;
import com.example.graph.model.GraphNode;
import com.example.graph.model.NodeTransaction;
import com.example.graph.web.dto.AmountTotals;
import com.example.graph.web.dto.ChildrenTransactionsResponse;
import com.example.graph.web.dto.LevelAggregate;
import com.example.graph.web.dto.NodeDetailsResponse;
import com.example.graph.web.dto.NodeSummary;
import com.example.graph.web.dto.OwnedTransaction;
import com.example.graph.web.dto.TreeNode;
import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Read-only queries over the {@link GraphIndex}.
 * Every walk (up the parent chain or down the children) keeps a visited set, so bad data
 * with cycles ends in a {@link GraphCycleException} instead of an infinite loop.
 */
@Service
public class GraphService {

    public static final int DEFAULT_MAX_DEPTH = 1;
    public static final int MIN_MAX_DEPTH = 0;
    public static final int MAX_MAX_DEPTH = 5;

    private final GraphIndex index;

    public GraphService(GraphIndex index) {
        this.index = index;
    }

    public NodeDetailsResponse getNodeDetails(String id, int maxDepth) {
        validateMaxDepth(maxDepth);
        GraphNode node = requireNode(id);
        Ancestry ancestry = ancestryOf(node);
        int level = ancestry.level();

        List<GraphNode> children = index.childrenOf(node.id());
        List<NodeSummary> childSummaries = children.stream()
                .map(child -> NodeSummary.of(child, level + 1, index.childrenOf(child.id()).size()))
                .toList();
        List<OwnedTransaction> nextLevelTransactions = children.stream()
                .flatMap(child -> child.transactions().stream().map(t -> OwnedTransaction.of(child, t)))
                .toList();

        List<TreeNode> childrenTree = maxDepth > 1
                ? buildChildrenTree(node, level, maxDepth)
                : null;

        return new NodeDetailsResponse(
                node.id(),
                node.parentId(),
                node.name(),
                node.accountNumber(),
                level,
                ancestry.isRoot(node),
                children.isEmpty(),
                ancestry.parentMissing(),
                ancestry.chainSummaries(index),
                childSummaries,
                node.transactions(),
                nextLevelTransactions,
                maxDepth,
                childrenTree,
                aggregateByLevel(node, level));
    }

    public ChildrenTransactionsResponse getChildrenTransactions(String id, TransactionFilter filter) {
        GraphNode node = requireNode(id);
        int level = ancestryOf(node).level();
        List<GraphNode> children = index.childrenOf(node.id());

        List<OwnedTransaction> matches = children.stream()
                .flatMap(child -> child.transactions().stream()
                        .filter(filter::matches)
                        .map(t -> OwnedTransaction.of(child, t)))
                .toList();

        var applied = new ChildrenTransactionsResponse.AppliedFilters(
                filter.minAmount(), filter.maxAmount(),
                filter.txnType() == null ? null : filter.txnType().name(),
                filter.direction() == null ? null : filter.direction().name());

        return new ChildrenTransactionsResponse(node.id(), node.parentId(), node.name(), node.accountNumber(),
                level, applied, children.size(), matches.size(), matches);
    }

    // ---------------------------------------------------------------- parent chain / level

    /**
     * Walks parentId links upwards. Stops at a null parentId (real root) or at a parentId that
     * is not in the dataset (orphan, treated as root). Revisiting a node means a cycle.
     */
    Ancestry ancestryOf(GraphNode node) {
        LinkedHashSet<String> visited = new LinkedHashSet<>();
        visited.add(node.id());
        List<GraphNode> chain = new ArrayList<>(); // direct parent first
        boolean parentMissing = false;

        String parentId = node.parentId();
        while (parentId != null) {
            GraphNode parent = index.findById(parentId).orElse(null);
            if (parent == null) {
                // Only the node's own parent being missing makes *this* node "parentMissing";
                // a missing parent higher up just means the chain starts at an orphan.
                parentMissing = chain.isEmpty();
                break;
            }
            if (!visited.add(parent.id())) {
                throw new GraphCycleException(cyclePath(visited, parent.id()));
            }
            chain.add(parent);
            parentId = parent.parentId();
        }
        Collections.reverse(chain); // root first
        return new Ancestry(chain, parentMissing);
    }

    record Ancestry(List<GraphNode> chainRootFirst, boolean parentMissing) {

        int level() {
            return chainRootFirst.size();
        }

        boolean isRoot(GraphNode node) {
            return node.parentId() == null || parentMissing;
        }

        List<NodeSummary> chainSummaries(GraphIndex index) {
            List<NodeSummary> result = new ArrayList<>(chainRootFirst.size());
            for (int i = 0; i < chainRootFirst.size(); i++) {
                GraphNode n = chainRootFirst.get(i);
                result.add(NodeSummary.of(n, i, index.childrenOf(n.id()).size()));
            }
            return result;
        }
    }

    // ---------------------------------------------------------------- children tree

    private List<TreeNode> buildChildrenTree(GraphNode root, int rootLevel, int maxDepth) {
        Set<String> visited = new HashSet<>();
        visited.add(root.id());
        return subtree(root, rootLevel, 1, maxDepth, visited);
    }

    private List<TreeNode> subtree(GraphNode parent, int parentLevel, int depth, int maxDepth, Set<String> visited) {
        List<TreeNode> result = new ArrayList<>();
        for (GraphNode child : index.childrenOf(parent.id())) {
            if (!visited.add(child.id())) {
                throw new GraphCycleException(List.of(parent.id(), child.id()));
            }
            List<GraphNode> grandChildren = index.childrenOf(child.id());
            boolean canGoDeeper = depth < maxDepth;
            List<TreeNode> nested = canGoDeeper
                    ? subtree(child, parentLevel + 1, depth + 1, maxDepth, visited)
                    : List.of();
            result.add(new TreeNode(child.id(), child.name(), child.accountNumber(), parentLevel + 1,
                    child.transactions().size(), !canGoDeeper && !grandChildren.isEmpty(), nested));
        }
        return result;
    }

    // ---------------------------------------------------------------- per-level aggregates

    /** BFS over the whole subtree under {@code root} (not limited by maxDepth). */
    private List<LevelAggregate> aggregateByLevel(GraphNode root, int rootLevel) {
        List<LevelAggregate> result = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        visited.add(root.id());
        Deque<GraphNode> currentLevel = new ArrayDeque<>(List.of(root));
        int depth = 0;

        while (!currentLevel.isEmpty()) {
            Deque<GraphNode> nextLevel = new ArrayDeque<>();
            int txnCount = 0;
            Map<String, AmountTotals> totals = new TreeMap<>();

            for (GraphNode node : currentLevel) {
                for (NodeTransaction t : node.transactions()) {
                    txnCount++;
                    String currency = t.currency() == null ? "UNKNOWN" : t.currency();
                    totals.compute(currency, (c, sum) ->
                            (sum == null ? AmountTotals.ZERO : sum).add(t.direction(), t.amount()));
                }
                for (GraphNode child : index.childrenOf(node.id())) {
                    if (!visited.add(child.id())) {
                        throw new GraphCycleException(List.of(node.id(), child.id()));
                    }
                    nextLevel.add(child);
                }
            }
            result.add(new LevelAggregate(rootLevel + depth, depth, currentLevel.size(), txnCount, totals));
            currentLevel = nextLevel;
            depth++;
        }
        return result;
    }

    // ---------------------------------------------------------------- helpers

    private GraphNode requireNode(String id) {
        return index.findById(id).orElseThrow(() -> new NodeNotFoundException(id));
    }

    private static void validateMaxDepth(int maxDepth) {
        if (maxDepth < MIN_MAX_DEPTH || maxDepth > MAX_MAX_DEPTH) {
            throw new InvalidRequestException("INVALID_MAX_DEPTH",
                    "maxDepth must be between " + MIN_MAX_DEPTH + " and " + MAX_MAX_DEPTH + " but was " + maxDepth);
        }
    }

    /** Builds e.g. [A, B, C, A] from the visit order and the node that was seen twice. */
    private static List<String> cyclePath(LinkedHashSet<String> visited, String repeated) {
        List<String> order = new ArrayList<>(visited);
        List<String> path = new ArrayList<>(order.subList(order.indexOf(repeated), order.size()));
        path.add(repeated);
        return path;
    }
}
