package com.example.graph.service;

import com.example.graph.exception.GraphCycleException;
import com.example.graph.exception.InvalidRequestException;
import com.example.graph.exception.NodeNotFoundException;
import com.example.graph.index.GraphIndex;
import com.example.graph.model.TxnType;
import com.example.graph.web.dto.LevelAggregate;
import com.example.graph.web.dto.NodeDetailsResponse;
import com.example.graph.web.dto.NodeSummary;
import com.example.graph.web.dto.TreeNode;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static com.example.graph.TestNodes.node;
import static com.example.graph.TestNodes.txn;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GraphServiceTest {

    private final GraphService service = new GraphService(new GraphIndex(List.of(
            node("E", "C", txn("t5", "DEBIT", "POS", "50")),
            node("D", "A"),
            node("C", "A", txn("t3", "CREDIT", "SALARY", "300"), txn("t4", "DEBIT", "ATM", "40")),
            node("B", "R", txn("t2", "DEBIT", "POS", "20")),
            node("A", "R", txn("t1", "CREDIT", "TRANSFER", "100")),
            node("R", null, txn("t0", "CREDIT", "SALARY", "1000")),
            node("O", "MISSING"),
            node("P", "O"))));

    @Test
    void rootNode() {
        NodeDetailsResponse r = service.getNodeDetails("R", 1);

        assertThat(r.level()).isZero();
        assertThat(r.isRoot()).isTrue();
        assertThat(r.isLeaf()).isFalse();
        assertThat(r.parentMissing()).isFalse();
        assertThat(r.parentChain()).isEmpty();
        assertThat(r.children()).extracting(NodeSummary::id).containsExactly("A", "B");
        assertThat(r.children()).extracting(NodeSummary::level).containsOnly(1);
        assertThat(r.nextLevelTransactions()).extracting(t -> t.nodeId() + ":" + t.txnId())
                .containsExactly("A:t1", "B:t2");
        assertThat(r.childrenTree()).isNull();
    }

    @Test
    void deepNodeHasLevelAndChainFromRoot() {
        NodeDetailsResponse r = service.getNodeDetails("E", 1);

        assertThat(r.level()).isEqualTo(3);
        assertThat(r.isRoot()).isFalse();
        assertThat(r.isLeaf()).isTrue();
        assertThat(r.parentChain()).extracting(NodeSummary::id).containsExactly("R", "A", "C");
        assertThat(r.parentChain()).extracting(NodeSummary::level).containsExactly(0, 1, 2);
        assertThat(r.children()).isEmpty();
        assertThat(r.nextLevelTransactions()).isEmpty();
    }

    @Test
    void orphanIsTreatedAsRoot() {
        NodeDetailsResponse r = service.getNodeDetails("O", 1);

        assertThat(r.level()).isZero();
        assertThat(r.isRoot()).isTrue();
        assertThat(r.parentMissing()).isTrue();
        assertThat(r.parentId()).isEqualTo("MISSING");
        assertThat(r.parentChain()).isEmpty();
        assertThat(r.isLeaf()).isFalse();
        assertThat(r.children()).extracting(NodeSummary::id).containsExactly("P");
    }

    @Test
    void childOfOrphanCountsFromTheOrphan() {
        NodeDetailsResponse r = service.getNodeDetails("P", 1);

        assertThat(r.level()).isEqualTo(1);
        assertThat(r.isRoot()).isFalse();
        assertThat(r.parentMissing()).isFalse();
        assertThat(r.parentChain()).extracting(NodeSummary::id).containsExactly("O");
    }

    @Test
    void unknownNodeThrowsNotFound() {
        assertThatThrownBy(() -> service.getNodeDetails("N999", 1))
                .isInstanceOf(NodeNotFoundException.class)
                .hasMessage("Graph node N999 does not exist");
    }

    @Test
    void maxDepthOutOfRangeIsRejected() {
        assertThatThrownBy(() -> service.getNodeDetails("R", -1)).isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> service.getNodeDetails("R", 6)).isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void childrenTreeRespectsMaxDepthAndMarksTruncation() {
        List<TreeNode> tree = service.getNodeDetails("R", 2).childrenTree();

        assertThat(tree).extracting(TreeNode::id).containsExactly("A", "B");
        TreeNode a = tree.get(0);
        assertThat(a.level()).isEqualTo(1);
        assertThat(a.truncated()).isFalse();
        assertThat(a.children()).extracting(TreeNode::id).containsExactly("C", "D");
        TreeNode c = a.children().get(0);
        assertThat(c.children()).isEmpty();
        assertThat(c.truncated()).isTrue();   // C has child E beyond depth 2
        assertThat(a.children().get(1).truncated()).isFalse(); // D is a real leaf

        List<TreeNode> full = service.getNodeDetails("R", 5).childrenTree();
        assertThat(full.get(0).children().get(0).children()).extracting(TreeNode::id).containsExactly("E");
    }

    @Test
    void aggregatesWholeSubtreeByLevel() {
        List<LevelAggregate> levels = service.getNodeDetails("R", 1).levelAggregates();

        assertThat(levels).extracting(LevelAggregate::level).containsExactly(0, 1, 2, 3);
        assertThat(levels).extracting(LevelAggregate::nodeCount).containsExactly(1, 2, 2, 1);
        assertThat(levels).extracting(LevelAggregate::transactionCount).containsExactly(1, 2, 2, 1);

        var level2 = levels.get(2).amountsByCurrency().get("INR");   // C: +300, -40 ; D: none
        assertThat(level2.credit()).isEqualByComparingTo("300");
        assertThat(level2.debit()).isEqualByComparingTo("40");
        assertThat(level2.net()).isEqualByComparingTo("260");
        assertThat(level2.gross()).isEqualByComparingTo("340");
    }

    @Test
    void aggregatesUseAbsoluteLevelAndRelativeDepth() {
        List<LevelAggregate> levels = service.getNodeDetails("C", 1).levelAggregates();
        assertThat(levels).extracting(LevelAggregate::level).containsExactly(2, 3);
        assertThat(levels).extracting(LevelAggregate::depth).containsExactly(0, 1);
    }

    @Test
    void filtersChildTransactions() {
        var all = service.getChildrenTransactions("A", TransactionFilter.NONE);
        assertThat(all.level()).isEqualTo(1);
        assertThat(all.childCount()).isEqualTo(2);
        assertThat(all.transactions()).extracting(t -> t.txnId()).containsExactly("t3", "t4");

        var atm = service.getChildrenTransactions("A", new TransactionFilter(null, null, TxnType.ATM, null));
        assertThat(atm.transactions()).extracting(t -> t.txnId()).containsExactly("t4");

        var range = service.getChildrenTransactions("A",
                new TransactionFilter(new BigDecimal("41"), new BigDecimal("300"), null, null));
        assertThat(range.transactions()).extracting(t -> t.txnId()).containsExactly("t3"); // bounds inclusive
    }

    @Test
    void filterRejectsInvertedRange() {
        assertThatThrownBy(() -> new TransactionFilter(BigDecimal.TEN, BigDecimal.ONE, null, null))
                .isInstanceOf(InvalidRequestException.class);
    }

    // ------------------------------------------------------------------ cycles

    @Test
    void selfLoopIsDetected() {
        GraphService s = new GraphService(new GraphIndex(List.of(node("S", "S"))));
        assertThatThrownBy(() -> s.getNodeDetails("S", 1))
                .isInstanceOf(GraphCycleException.class)
                .satisfies(e -> assertThat(((GraphCycleException) e).getCyclePath()).containsExactly("S", "S"));
    }

    @Test
    void cycleAboveTheNodeIsDetected() {
        // X -> A -> B -> A
        GraphService s = new GraphService(new GraphIndex(List.of(
                node("A", "B"), node("B", "A"), node("X", "A"))));

        assertThatThrownBy(() -> s.getNodeDetails("X", 1))
                .isInstanceOf(GraphCycleException.class)
                .satisfies(e -> assertThat(((GraphCycleException) e).getCyclePath()).containsExactly("A", "B", "A"));
        assertThatThrownBy(() -> s.getChildrenTransactions("A", TransactionFilter.NONE))
                .isInstanceOf(GraphCycleException.class);
    }

    @Test
    void nodesOutsideACycleStillWork() {
        GraphService s = new GraphService(new GraphIndex(List.of(
                node("A", "B"), node("B", "A"), node("R", null), node("K", "R"))));
        assertThat(s.getNodeDetails("K", 3).level()).isEqualTo(1);
    }
}
