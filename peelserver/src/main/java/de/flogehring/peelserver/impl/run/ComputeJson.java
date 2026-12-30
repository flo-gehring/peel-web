package de.flogehring.peelserver.impl.run;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** JSON crossing a script execution boundary must not round decimal bindings. */
public final class ComputeJson {
    private ComputeJson() {}

    public static JsonMapper mapper() {
        return configure(JsonMapper.builder()).build();
    }

    public static JsonMapper.Builder configure(JsonMapper.Builder builder) {
        return builder.enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    }
}
