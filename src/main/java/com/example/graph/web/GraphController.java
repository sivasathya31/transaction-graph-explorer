package com.example.graph.web;

import com.example.graph.model.Direction;
import com.example.graph.model.TxnType;
import com.example.graph.service.GraphService;
import com.example.graph.service.TransactionFilter;
import com.example.graph.web.dto.ChildrenTransactionsResponse;
import com.example.graph.web.dto.NodeDetailsResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/graph/nodes")
public class GraphController {

    private final GraphService graphService;

    public GraphController(GraphService graphService) {
        this.graphService = graphService;
    }

    /**
     * Node details, level, parent chain, direct children and their transactions.
     * maxDepth (0-5, default 1): when greater than 1 a nested childrenTree is added.
     */
    @GetMapping("/{id}")
    public NodeDetailsResponse getNode(@PathVariable String id,
                                       @RequestParam(defaultValue = "" + GraphService.DEFAULT_MAX_DEPTH) int maxDepth) {
        return graphService.getNodeDetails(id, maxDepth);
    }

    /** Transactions of the node's direct children, optionally filtered. All filters are optional. */
    @GetMapping("/{id}/children-transactions")
    public ChildrenTransactionsResponse getChildrenTransactions(@PathVariable String id,
                                                                @RequestParam(required = false) BigDecimal minAmount,
                                                                @RequestParam(required = false) BigDecimal maxAmount,
                                                                @RequestParam(required = false) String txnType,
                                                                @RequestParam(required = false) String direction) {
        TransactionFilter filter = new TransactionFilter(
                minAmount,
                maxAmount,
                isBlank(txnType) ? null : TxnType.parse(txnType),
                isBlank(direction) ? null : Direction.parse(direction));
        return graphService.getChildrenTransactions(id, filter);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
