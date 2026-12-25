package com.designgen.infrastructure.config;

/**
 * JSON Schema of the ReAct agent's final answer - the shape {@code PromptConstants.REACT_SYSTEM_PROMPT} asks for and
 * {@code ReActNode.buildResult} reads. Sent as a strict {@code response_format} on the OpenRouter reasoning model.
 * Strict mode wants every property listed in {@code required} and {@code additionalProperties: false}.
 */
final class DesignSummarySchema {

    static final String JSON = """
            {
              "type": "object",
              "properties": {
                "style": {"type": "string", "description": "Interior style, e.g. Скандинавский минимализм"},
                "mood": {"type": "string", "description": "Mood of the design"},
                "roomType": {"type": "string", "description": "Room type, e.g. Гостиная"},
                "colorPalette": {"type": "array", "items": {"type": "string"}, "description": "Main colours"},
                "keyElements": {"type": "array", "items": {"type": "string"}, "description": "Key design elements"},
                "generatedImagePath": {"type": "string", "description": "Exact path returned by the generateImage tool"},
                "products": {
                  "type": "array",
                  "description": "Matched products; empty array if none",
                  "items": {
                    "type": "object",
                    "properties": {
                      "productId": {"type": "string"},
                      "name": {"type": "string"},
                      "category": {"type": "string"},
                      "price": {"type": "number"},
                      "purchaseUrl": {"type": "string"}
                    },
                    "required": ["productId", "name", "category", "price", "purchaseUrl"],
                    "additionalProperties": false
                  }
                },
                "description": {"type": "string", "description": "Short description of the transformation"}
              },
              "required": ["style", "mood", "roomType", "colorPalette", "keyElements", "generatedImagePath", "products", "description"],
              "additionalProperties": false
            }
            """;

    private DesignSummarySchema() {
    }
}
