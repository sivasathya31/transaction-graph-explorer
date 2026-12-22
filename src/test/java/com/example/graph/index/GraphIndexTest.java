package com.example.graph.index;

import com.example.graph.exception.GraphDataException;
import com.example.graph.model.GraphNode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Stream;

import static com.example.graph.TestNodes.node;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GraphIndexTest {

    @Test
    void childrenAreSortedNaturallyEvenWhenInputIsShuffled() {
        GraphIndex index = new GraphIndex(List.of(
                node("N10", "N1"), node("N2", "N1"), node("N1", null), node("N3", "N1")));

        assertThat(index.childrenOf("N1")).extracting(GraphNode::id).containsExactly("N2", "N3", "N10");
        assertThat(index.childrenOf("N2")).isEmpty();
        assertThat(index.allNodes()).extracting(GraphNode::id).containsExactly("N1", "N2", "N3", "N10");
    }

    @Test
    void rejectsDuplicateIds() {
        assertThatThrownBy(() -> new GraphIndex(List.of(node("N1", null), node("N1", null))))
                .isInstanceOf(GraphDataException.class)
                .hasMessageContaining("Duplicate node id: N1");
    }

    @Test
    void rejectsBlankIds() {
        assertThatThrownBy(() -> new GraphIndex(List.of(node(" ", null))))
                .isInstanceOf(GraphDataException.class);
    }

    @Test
    void findsOrphans() {
        GraphIndex index = new GraphIndex(List.of(node("N1", null), node("N19", "N99")));
        assertThat(index.orphans()).extracting(GraphNode::id).containsExactly("N19");
    }

    @Test
    void findsEachCycleOnce() {
        GraphIndex index = new GraphIndex(List.of(
                node("A", "C"), node("B", "A"), node("C", "B"), // A -> C -> B -> A
                node("X", "A"),                                  // hangs off the cycle
                node("S", "S"),                                  // self loop
                node("R", null), node("K", "R")));               // healthy

        List<List<String>> cycles = index.findCycles();

        assertThat(cycles).hasSize(2);
        assertThat(cycles).anySatisfy(c -> assertThat(c).containsExactly("A", "C", "B", "A"));
        assertThat(cycles).anySatisfy(c -> assertThat(c).containsExactly("S", "S"));
    }

    @Test
    void comparatorOrdersNumbersByValue() {
        List<String> sorted = Stream.of("N10", "N2", "N1", "M5", "N02", "N")
                .sorted(NodeIdComparator.INSTANCE).toList();
        assertThat(sorted).containsExactly("M5", "N", "N1", "N02", "N2", "N10");
    }
}
