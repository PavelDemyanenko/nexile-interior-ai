package com.designgen.application.graph;

import org.bsc.langgraph4j.CompiledGraph;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class DesignGraph {

  @Qualifier("graph-flow")
  private final CompiledGraph<DesignState> compiledGraph;

  public CompiledGraph<DesignState> getGraph() {
    return compiledGraph;
  }
}
