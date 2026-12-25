package com.designgen.domain.state;

import java.util.HashMap;
import java.util.Map;

public class GraphStateMap extends HashMap<String, Object> {
  private static final long serialVersionUID = 1L;

  public GraphStateMap metadata(Map<String, Object> metadata) {
    put(GraphStateFields.METADATA, metadata);
    return this;
  }
}
