package de.flogehring.peelserver.impl.run;

import de.flogehring.peelserver.api.error.ApiRequestException;
import java.util.List;
import java.util.Map;

public final class PlaygroundLimits {
    private static final tools.jackson.databind.json.JsonMapper JSON = ComputeJson.mapper();
    private PlaygroundLimits() {}

    public static void source(String script, List<ExpectedBinding> expected, ComputeMode mode) {
        mode.inputLimits().validate(script, expected, PlaygroundLimits::tooLarge);
    }

    public static void bindings(Map<String, Object> bindings, ComputeMode mode) {
        if (bindings == null) throw new IllegalArgumentException("Bindings must be a JSON object");
        int maxDepth = mode.bindingDepth();
        int maxBytes = mode.bindingBytes();
        int[] remainingNodes = { 8192 };
        checkValue(bindings, 0, maxDepth, remainingNodes);
        if (JSON.writeValueAsBytes(bindings).length > maxBytes) throw tooLarge("Bindings");
    }

    private static void checkValue(Object value, int depth, int maxDepth, int[] remainingNodes) {
        if (depth > maxDepth || --remainingNodes[0] < 0) throw tooLarge("Bindings");
        if (value instanceof Map<?, ?> map) {
            for (var entry : map.entrySet()) {
                if (!(entry.getKey() instanceof String key) || key.length() > 1024) throw tooLarge("Binding key");
                checkValue(entry.getValue(), depth + 1, maxDepth, remainingNodes);
            }
        } else if (value instanceof List<?> list) {
            for (var element : list) checkValue(element, depth + 1, maxDepth, remainingNodes);
        } else if (value instanceof String text && text.length() > 65536) {
            throw tooLarge("Binding value");
        }
    }

    public static ApiRequestException tooLarge(String field) {
        return new ApiRequestException(413, "playground_input_too_large", field + " exceeds the playground size limit.");
    }

    public static ApiRequestException tooLarge(ScriptInputLimits.Field field) {
        return tooLarge(field == ScriptInputLimits.Field.SOURCE ? "Script" : "Expected bindings");
    }
}
