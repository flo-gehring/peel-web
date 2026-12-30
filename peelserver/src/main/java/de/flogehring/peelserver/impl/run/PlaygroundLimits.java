package de.flogehring.peelserver.impl.run;

import de.flogehring.peelserver.impl.auth.AuthRequestException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

public final class PlaygroundLimits {
    private PlaygroundLimits() {}

    public static void source(String script, List<ExpectedBinding> expected, ComputeMode mode) {
        int sourceLimit = mode == ComputeMode.PUBLIC_PLAYGROUND ? 16 * 1024 : 64 * 1024;
        if (script == null || script.length() > sourceLimit || script.getBytes(StandardCharsets.UTF_8).length > sourceLimit * (mode == ComputeMode.PUBLIC_PLAYGROUND ? 1 : 4))
            throw tooLarge("Script");
        if (expected == null || expected.size() > (mode == ComputeMode.PUBLIC_PLAYGROUND ? 64 : 256))
            throw tooLarge("Expected bindings");
        long length = 0;
        for (var binding : expected) {
            if (binding == null || binding.name() == null || binding.description() == null)
                throw new IllegalArgumentException("Invalid expected binding");
            length += (long) binding.name().length() + binding.description().length();
        }
        if (length > (mode == ComputeMode.PUBLIC_PLAYGROUND ? 16 * 1024 : 64 * 1024)) throw tooLarge("Expected bindings");
        ExpectedBindings.validate(expected);
    }

    public static void bindings(Map<String, Object> bindings, ComputeMode mode) {
        if (bindings == null) throw new IllegalArgumentException("Bindings must be a JSON object");
        int maxDepth = mode == ComputeMode.PUBLIC_PLAYGROUND ? 16 : 32;
        int maxBytes = mode == ComputeMode.PUBLIC_PLAYGROUND ? 32 * 1024 : 128 * 1024;
        int[] remainingNodes = { 8192 };
        checkValue(bindings, 0, maxDepth, remainingNodes);
        if (PeelScriptWorker.JSON.writeValueAsBytes(bindings).length > maxBytes) throw tooLarge("Bindings");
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

    public static AuthRequestException tooLarge(String field) {
        return new AuthRequestException(413, "playground_input_too_large", field + " exceeds the playground size limit.");
    }
}
