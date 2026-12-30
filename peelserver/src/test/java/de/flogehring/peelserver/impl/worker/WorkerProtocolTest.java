package de.flogehring.peelserver.impl.worker;

import de.flogehring.peelserver.impl.run.ComputeMode;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class WorkerProtocolTest {
    @Test void preservesExactValuesInWorkerEnvelope() {
        var decimal = new BigDecimal("0.1234567890123456789");
        var integer = new BigInteger("900719925474099312345");
        var input = new WorkerProtocol.PlaygroundScript("amount;", Map.of("decimal", decimal, "integer", integer),
                ComputeMode.PERSONAL_PLAYGROUND);
        var request = new WorkerProtocol.Request(WorkerProtocol.Operation.PLAYGROUND_SCRIPT,
                WorkerProtocol.JSON.valueToTree(input), "test", null);
        var received = WorkerProtocol.JSON.readValue(WorkerProtocol.JSON.writeValueAsBytes(request), WorkerProtocol.Request.class);
        var decoded = WorkerProtocol.JSON.treeToValue(received.input(), WorkerProtocol.PlaygroundScript.class);
        assertThat(decoded.bindings()).containsEntry("decimal", decimal).containsEntry("integer", integer);
    }
}
