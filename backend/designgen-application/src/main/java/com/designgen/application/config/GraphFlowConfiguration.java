package com.designgen.application.config;

import java.util.List;

import org.bsc.langgraph4j.CompileConfig;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphStateException;
import org.bsc.langgraph4j.checkpoint.BaseCheckpointSaver;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.designgen.application.graph.DesignState;
import com.designgen.application.graph.GraphFlowBuilder;
import com.designgen.application.nodes.FormatResponseNode;
import com.designgen.application.nodes.ReActNode;
import com.designgen.application.serializer.GraphStateSerializer;
import com.designgen.application.service.PromptService;
import com.designgen.application.tools.ImageGenerationTool;
import com.designgen.application.tools.PresetTool;
import com.designgen.application.tools.ProductTool;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class GraphFlowConfiguration {

    private final GraphStateSerializer stateSerializer;
    private final FormatResponseNode formatResponseNode;
    private final ReActNode reActNode;

    @Autowired(required = false)
    @Qualifier("design-checkpoint")
    private BaseCheckpointSaver checkpointSaver;

    @Bean
    @Qualifier("graph-flow")
    public CompiledGraph<DesignState> graphFlow(
            @Autowired(required = false) List<ToolCallbackProvider> mcpToolProviders)
            throws GraphStateException {

        log.info("Building ReAct graph flow...");

        GraphFlowBuilder builder = new GraphFlowBuilder();
        builder.setStateSerializer(stateSerializer);
        builder.setReActNode(reActNode);
        builder.setFormatResponseNode(formatResponseNode);

        if (mcpToolProviders != null && !mcpToolProviders.isEmpty()) {
            log.info("MCP Tool Providers found: {}", mcpToolProviders.size());
        }

        var graph = builder.build();

        CompileConfig.Builder compileConfigBuilder = CompileConfig.builder()
                .releaseThread(true);
        if (checkpointSaver != null) {
            compileConfigBuilder.checkpointSaver(checkpointSaver);
            log.info("PostgresSaver checkpoint configured");
        }

        CompiledGraph<DesignState> compiledGraph = graph.compile(compileConfigBuilder.build());

        log.info("ReAct graph flow successfully compiled");
        return compiledGraph;
    }
}
