package com.example.graph.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.util.List;

/** Response of GET /api/graph/nodes/{id}/children-transactions. */
public record ChildrenTransactionsResponse(
        String id,
        @JsonInclude(JsonInclude.Include.ALWAYS) String parentId,
        String name,
        String accountNumber,
        int level,
        AppliedFilters filters,
        int childCount,
        int matchCount,
        List<OwnedTransaction> transactions) {

    public record AppliedFilters(BigDecimal minAmount, BigDecimal maxAmount, String txnType, String direction) {
    }
}
