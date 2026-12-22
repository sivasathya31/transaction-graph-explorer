package com.example.graph.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The app must start with a cyclic dataset and answer with a clear error instead of looping. */
@SpringBootTest(properties = "graph.data-location=classpath:cyclic-graph.json")
@AutoConfigureMockMvc
class CyclicGraphControllerTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void cycleIsReportedNotLooped() throws Exception {
        mvc.perform(get("/api/graph/nodes/C2").param("maxDepth", "5"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("GRAPH_CYCLE_DETECTED"))
                .andExpect(jsonPath("$.details.cycle", contains("C2", "C1", "C3", "C2")));

        mvc.perform(get("/api/graph/nodes/C1/children-transactions"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("GRAPH_CYCLE_DETECTED"));
    }

    @Test
    void healthyNodesStillWork() throws Exception {
        mvc.perform(get("/api/graph/nodes/OK"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isRoot").value(true));
    }
}
