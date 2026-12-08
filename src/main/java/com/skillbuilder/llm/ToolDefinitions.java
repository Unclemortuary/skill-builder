package com.skillbuilder.llm;

import java.util.List;
import java.util.Map;

import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.Tool;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads tool definitions written as JSON in the format of the Anthropic API: a list of objects with
 * name, description, input_schema and optionally strict. They live in a text file, so they can be
 * read and reviewed as the model sees them.
 */
public final class ToolDefinitions {

    private ToolDefinitions() {
    }

    public static List<Tool> read(String json) {
        JsonMapper mapper = JsonMapper.shared();
        return mapper.readTree(json).valueStream()
                .map(definition -> toTool(mapper, definition))
                .toList();
    }

    private static Tool toTool(JsonMapper mapper, JsonNode definition) {
        return JsonValue.from(mapper.convertValue(definition, Map.class)).convert(Tool.class);
    }
}
