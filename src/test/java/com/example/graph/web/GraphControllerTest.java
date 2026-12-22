package com.example.graph.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** End-to-end tests against the real dataset in src/main/resources. */
@SpringBootTest
@AutoConfigureMockMvc
class GraphControllerTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void rootNodeN1() throws Exception {
        mvc.perform(get("/api/graph/nodes/N1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("N1"))
                .andExpect(jsonPath("$.accountNumber").value("ACC1001"))
                .andExpect(jsonPath("$.parentId").hasJsonPath())   // present as null, not omitted
                .andExpect(jsonPath("$.parentId").isEmpty())
                .andExpect(jsonPath("$.level").value(0))
                .andExpect(jsonPath("$.isRoot").value(true))
                .andExpect(jsonPath("$.isLeaf").value(false))
                .andExpect(jsonPath("$.parentChain", hasSize(0)))
                .andExpect(jsonPath("$.children[*].id", contains("N2", "N3")))
                .andExpect(jsonPath("$.transactions", hasSize(5)))
                .andExpect(jsonPath("$.nextLevelTransactions", hasSize(10)))
                .andExpect(jsonPath("$.nextLevelTransactions[0].nodeId").value("N2"))
                .andExpect(jsonPath("$.childrenTree").doesNotExist())
                // level 1 = N2 + N3: credits 7750, debits 7500
                .andExpect(jsonPath("$.levelAggregates[*].nodeCount", contains(1, 2, 4, 6)))
                .andExpect(jsonPath("$.levelAggregates[1].amountsByCurrency.INR.credit").value(7750.0))
                .andExpect(jsonPath("$.levelAggregates[1].amountsByCurrency.INR.debit").value(7500.0))
                .andExpect(jsonPath("$.levelAggregates[1].amountsByCurrency.INR.net").value(250.0));
    }

    @Test
    void deepNodeN8() throws Exception {
        mvc.perform(get("/api/graph/nodes/N8"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.level").value(3))
                .andExpect(jsonPath("$.isRoot").value(false))
                .andExpect(jsonPath("$.isLeaf").value(true))
                .andExpect(jsonPath("$.parentChain[*].id", contains("N1", "N2", "N4")))
                .andExpect(jsonPath("$.children", hasSize(0)))
                .andExpect(jsonPath("$.nextLevelTransactions", hasSize(0)));
    }

    @Test
    void orphanN19() throws Exception {
        mvc.perform(get("/api/graph/nodes/N19"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parentId").value("N99"))
                .andExpect(jsonPath("$.parentMissing").value(true))
                .andExpect(jsonPath("$.level").value(0))
                .andExpect(jsonPath("$.isRoot").value(true))
                .andExpect(jsonPath("$.isLeaf").value(true))
                .andExpect(jsonPath("$.parentChain", hasSize(0)));
    }

    @Test
    void unknownNodeIs404() throws Exception {
        mvc.perform(get("/api/graph/nodes/N999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NODE_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Graph node N999 does not exist"));
    }

    @Test
    void childrenTreeWithMaxDepth3() throws Exception {
        mvc.perform(get("/api/graph/nodes/N1").param("maxDepth", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maxDepth").value(3))
                .andExpect(jsonPath("$.childrenTree[*].id", contains("N2", "N3")))
                .andExpect(jsonPath("$.childrenTree[0].children[*].id", contains("N4", "N5")))
                .andExpect(jsonPath("$.childrenTree[0].children[0].children[*].id", contains("N8", "N9")))
                .andExpect(jsonPath("$.childrenTree[0].children[0].children[0].level").value(3));
    }

    @Test
    void childrenTreeMarksTruncatedBranches() throws Exception {
        mvc.perform(get("/api/graph/nodes/N14").param("maxDepth", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.childrenTree[0].id").value("N15"))
                .andExpect(jsonPath("$.childrenTree[0].children[0].id").value("N16"))
                .andExpect(jsonPath("$.childrenTree[0].children[0].truncated").value(true));
    }

    @Test
    void invalidMaxDepthIs400() throws Exception {
        for (String bad : new String[] {"-1", "6", "11"}) {
            mvc.perform(get("/api/graph/nodes/N1").param("maxDepth", bad))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("INVALID_MAX_DEPTH"));
        }
        mvc.perform(get("/api/graph/nodes/N1").param("maxDepth", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_PARAMETER"));
    }

    @Test
    void childrenTransactionsWithoutFilters() throws Exception {
        mvc.perform(get("/api/graph/nodes/N1/children-transactions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("N1"))
                .andExpect(jsonPath("$.level").value(0))
                .andExpect(jsonPath("$.childCount").value(2))
                .andExpect(jsonPath("$.matchCount").value(10));
    }

    @Test
    void childrenTransactionsFilteredByTypeCaseInsensitive() throws Exception {
        mvc.perform(get("/api/graph/nodes/N1/children-transactions").param("txnType", "pos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.filters.txnType").value("POS"))
                .andExpect(jsonPath("$.transactions[*].txnId", contains("T6", "T10", "T14")))
                .andExpect(jsonPath("$.transactions[*].txnType", everyItem(is("POS"))));
    }

    @Test
    void childrenTransactionsFilteredByAmountRangeInclusive() throws Exception {
        mvc.perform(get("/api/graph/nodes/N1/children-transactions")
                        .param("minAmount", "1400").param("maxAmount", "1600"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transactions[*].txnId", contains("T8", "T9", "T10", "T11", "T12")));
    }

    @Test
    void childrenTransactionsCombinedFilters() throws Exception {
        mvc.perform(get("/api/graph/nodes/N1/children-transactions")
                        .param("txnType", "POS").param("minAmount", "1400").param("direction", "debit"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transactions[*].txnId", contains("T10", "T14")));
    }

    @Test
    void childrenTransactionsValidation() throws Exception {
        mvc.perform(get("/api/graph/nodes/N1/children-transactions").param("txnType", "CHEQUE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_TXN_TYPE"))
                .andExpect(jsonPath("$.message", containsString("POS")));
        mvc.perform(get("/api/graph/nodes/N1/children-transactions")
                        .param("minAmount", "2000").param("maxAmount", "1000"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_AMOUNT_RANGE"));
        mvc.perform(get("/api/graph/nodes/N1/children-transactions").param("minAmount", "lots"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_PARAMETER"));
        mvc.perform(get("/api/graph/nodes/N999/children-transactions"))
                .andExpect(status().isNotFound());
    }
}
