package com.designgen.application.agent;

import java.util.Optional;

import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.RunnableConfig;
import org.springframework.stereotype.Component;

import com.designgen.application.ai.RateLimitExhaustedException;
import com.designgen.application.graph.DesignGraph;
import com.designgen.application.graph.DesignState;
import com.designgen.domain.model.TaskStatus;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class DesignAgent {

    private final DesignGraph designGraph;

    public DesignState processRequest(DesignState initialState) {
        log.info("Processing design request: taskId={}", initialState.getTaskId());
        return executeGraph(initialState);
    }

    private DesignState executeGraph(DesignState initialState) {
        try {
            CompiledGraph<DesignState> graph = designGraph.getGraph();

            var config = RunnableConfig.builder().threadId(initialState.getTaskId()).build();

            // Feed the state data map directly (top-level keys) so custom fields
            // such as resolution/mode survive the graph round-trip. Using
            // Jackson convertValue would nest them under a "data" key and lose them.
            Optional<DesignState> result = graph.invoke(new java.util.HashMap<>(initialState.getData()), config);

            DesignState finalState = result.orElseThrow(() -> new IllegalStateException("Graph returned empty state"));

            if (TaskStatus.FAILED == finalState.getStatus()) {
                log.warn("Graph execution failed: {}", finalState.getError());
            } else {
                log.info("Graph execution completed successfully for task: {}", finalState.getTaskId());
            }

            return finalState;
        } catch (RateLimitExhaustedException e) {
            log.warn("Rate limit hit during graph execution for task: {}", initialState.getTaskId());
            throw e;
        } catch (Exception e) {
            Throwable cause = e.getCause();
            while (cause != null) {
                if (cause instanceof RateLimitExhaustedException) {
                    log.warn("Rate limit hit during graph execution for task: {}", initialState.getTaskId());
                    throw (RateLimitExhaustedException) cause;
                }
                cause = cause.getCause();
            }
            log.error("Error executing graph", e);
            initialState.fail("Execution exception: " + e.getMessage());
            return initialState;
        }
    }
}