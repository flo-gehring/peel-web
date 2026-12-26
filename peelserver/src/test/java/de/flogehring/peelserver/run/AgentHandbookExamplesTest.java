package de.flogehring.peelserver.run;

import de.flogehring.peelserver.impl.run.PeelExecutionService;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class AgentHandbookExamplesTest {
    @Test
    void evaluatesThePublishedExamples() throws IOException {
        var handbook = Files.readString(Path.of("../handbook/core/agenten.md"));
        var scripts = Pattern.compile("(?ms)^```text\\R(.*?)^```$").matcher(handbook).results()
                .map(match -> match.group(1)).toList();
        assertThat(scripts).hasSize(2);
        var json = Pattern.compile("(?ms)^```json\\R(.*?)^```$").matcher(handbook);
        assertThat(json.find()).isTrue();
        Map<String, Object> bindings = JsonMapper.builder().build()
                .readValue(json.group(1), new TypeReference<>() {});
        var execution = new PeelExecutionService(Duration.ofSeconds(5), 1, 100_000, 64, 500_000, 65_536);

        assertResult(execution, scripts.getFirst(), bindings, 119);
        assertResult(execution, scripts.getFirst(), Map.of("nettobetrag", 100, "steuersatz", 0), 100);
        assertResult(execution, scripts.getFirst(), Map.of("nettobetrag", 0, "steuersatz", 0.19), 0);
        assertResult(execution, scripts.getLast(), Map.of(), 90);
        assertResult(execution, scripts.getLast().replace("endpreis(100, True)", "endpreis(100, False)"),
                Map.of(), 100);
    }

    private static void assertResult(PeelExecutionService execution, String script,
                                     Map<String, Object> bindings, int expected) {
        var value = execution.execute(script, bindings).value().get("value");
        assertThat(value).isNotNull();
        assertThat(new BigDecimal(value.toString())).isEqualByComparingTo(BigDecimal.valueOf(expected));
    }
}
