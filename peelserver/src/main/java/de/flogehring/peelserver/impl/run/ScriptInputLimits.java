package de.flogehring.peelserver.impl.run;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Function;

/** Source and expected-binding limits with independent persistence and computation policies. */
public record ScriptInputLimits(int sourceChars, int sourceBytes, int expectedCount, int expectedChars) {
    public enum Field { SOURCE, EXPECTED_COUNT, EXPECTED_TEXT }

    public void validateSource(String script, Function<Field, RuntimeException> tooLarge) {
        if (script == null || script.length() > sourceChars ||
                script.getBytes(StandardCharsets.UTF_8).length > sourceBytes)
            throw tooLarge.apply(Field.SOURCE);
    }

    public void validate(String script, List<ExpectedBinding> expected, Function<Field, RuntimeException> tooLarge) {
        validateSource(script, tooLarge);
        if (expected == null) throw new IllegalArgumentException("Expected bindings must be a list");
        if (expected.size() > expectedCount) throw tooLarge.apply(Field.EXPECTED_COUNT);
        long length = 0;
        for (var binding : expected) {
            if (binding == null || binding.name() == null || binding.description() == null)
                throw new IllegalArgumentException("Invalid expected binding");
            length += (long) binding.name().length() + binding.description().length();
            if (length > expectedChars) throw tooLarge.apply(Field.EXPECTED_TEXT);
        }
        ExpectedBindings.validate(expected);
    }
}
