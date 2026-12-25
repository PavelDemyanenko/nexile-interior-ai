package com.designgen.application.graph;

import static org.bsc.langgraph4j.StateGraph.END;
import static org.bsc.langgraph4j.StateGraph.START;
import static org.bsc.langgraph4j.action.AsyncNodeAction.node_async;

import org.bsc.langgraph4j.GraphStateException;
import org.bsc.langgraph4j.StateGraph;

import com.designgen.application.nodes.FormatResponseNode;
import com.designgen.application.nodes.ReActNode;
import com.designgen.application.serializer.GraphStateSerializer;

import lombok.Setter;
import lombok.experimental.Accessors;

@Setter
@Accessors(chain = true)
public class GraphFlowBuilder {

    private GraphStateSerializer stateSerializer;

    private ReActNode reActNode;
    private FormatResponseNode formatResponseNode;

    public StateGraph<DesignState> build() throws GraphStateException {
        StateGraph<DesignState> graph = new StateGraph<>(stateSerializer);

        graph.addNode(GraphNodes.REACT_NODE, node_async(reActNode));
        graph.addNode(GraphNodes.FORMAT_RESPONSE_NODE, node_async(formatResponseNode));

        graph.addEdge(START, GraphNodes.REACT_NODE);
        graph.addEdge(GraphNodes.REACT_NODE, GraphNodes.FORMAT_RESPONSE_NODE);
        graph.addEdge(GraphNodes.FORMAT_RESPONSE_NODE, END);

        return graph;
    }
}
