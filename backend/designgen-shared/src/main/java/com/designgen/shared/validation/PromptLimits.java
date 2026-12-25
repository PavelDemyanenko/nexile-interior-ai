package com.designgen.shared.validation;

public final class PromptLimits {

  /**
   * Upper bound for {@code customPrompt} on every generation request. The mobile client compiles
   * its refine-settings toggles/sliders (~200 chars) plus at most 500 chars of free text into this
   * one field, so 1000 leaves headroom without being unbounded - this text is fed verbatim to the
   * ReAct agent's LLM, so an open-ended length is both a cost and a prompt-injection surface.
   * Mirrored client-side as COMPILED_PROMPT_MAX_LENGTH - keep the two in sync.
   */
  public static final int CUSTOM_PROMPT_MAX_LENGTH = 1000;

  private PromptLimits() {}
}
