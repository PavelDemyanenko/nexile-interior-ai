package com.designgen.application.serializer;

import org.bsc.langgraph4j.spring.ai.serializer.std.SpringAIStateSerializer;
import org.springframework.stereotype.Component;

import com.designgen.application.graph.DesignState;

@Component
public class GraphStateSerializer extends SpringAIStateSerializer<DesignState> {

  public GraphStateSerializer() {
    super(DesignState::new);
  }
}
