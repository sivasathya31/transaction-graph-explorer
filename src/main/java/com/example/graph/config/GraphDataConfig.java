package com.example.graph.config;

import com.example.graph.exception.GraphDataException;
import com.example.graph.index.GraphIndex;
import com.example.graph.model.GraphDataset;
import com.example.graph.model.GraphNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * Loads the JSON dataset once at startup and exposes it as a {@link GraphIndex} bean.
 * A missing or malformed file stops the application from starting (fail fast).
 * Orphans and cycles are only logged: they are handled per request.
 */
@Configuration
public class GraphDataConfig {

    private static final Logger log = LoggerFactory.getLogger(GraphDataConfig.class);

    @Bean
    public GraphIndex graphIndex(ObjectMapper objectMapper,
                                 @Value("${graph.data-location}") Resource dataFile) {
        GraphDataset dataset = read(objectMapper, dataFile);
        GraphIndex index = new GraphIndex(dataset.nodes());

        int txnCount = index.allNodes().stream().mapToInt(n -> n.transactions().size()).sum();
        log.info("Loaded {} graph nodes and {} transactions from {}", index.size(), txnCount, dataFile);

        for (GraphNode orphan : index.orphans()) {
            log.warn("Node {} references missing parent {}; it will be treated as a root (level 0)",
                    orphan.id(), orphan.parentId());
        }
        List<List<String>> cycles = index.findCycles();
        for (List<String> cycle : cycles) {
            log.warn("Cycle in parentId links: {}. Requests touching these nodes will return GRAPH_CYCLE_DETECTED",
                    String.join(" -> ", cycle));
        }
        return index;
    }

    private static GraphDataset read(ObjectMapper objectMapper, Resource dataFile) {
        if (!dataFile.exists()) {
            throw new GraphDataException("Graph data file not found: " + dataFile);
        }
        try (InputStream in = dataFile.getInputStream()) {
            GraphDataset dataset = objectMapper.readValue(in, GraphDataset.class);
            if (dataset == null) {
                throw new GraphDataException("Graph data file is empty: " + dataFile);
            }
            return dataset;
        } catch (IOException e) {
            throw new GraphDataException("Could not parse graph data file " + dataFile + ": " + e.getMessage(), e);
        }
    }
}
