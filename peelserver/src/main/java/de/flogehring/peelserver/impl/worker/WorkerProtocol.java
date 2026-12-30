package de.flogehring.peelserver.impl.worker;

import de.flogehring.peelserver.api.data.scripts.BlockDefinition;
import de.flogehring.peelserver.impl.documenttemplates.Document;
import de.flogehring.peelserver.impl.run.ExpectedBinding;
import de.flogehring.peelserver.impl.run.ComputeMode;
import de.flogehring.peelserver.impl.run.ComputeJson;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.channels.Channels;
import java.nio.channels.SocketChannel;
import java.time.Duration;
import java.util.List;
import java.util.Map;

final class WorkerProtocol {
    static final JsonMapper JSON = ComputeJson.mapper();
    static final Duration TASK_TIMEOUT = Duration.ofSeconds(60);
    static final Duration SOCKET_TIMEOUT = TASK_TIMEOUT.plusSeconds(5);
    static final int MAX_CALLS = 6;
    private static final int MAX_MESSAGE_BYTES = 32 * 1024 * 1024;

    enum Operation { SCRIPT, ANALYSIS, BLOCKS, PDF, PLAYGROUND_SCRIPT, PLAYGROUND_ANALYSIS }

    record Request(Operation operation, JsonNode input, String requestId, String jobId) {}
    record Response(JsonNode result, Failure error) {}
    record Failure(int status, String code, String message, Map<String, Object> details) {}
    record Script(String source, Map<String, Object> bindings) {}
    record Source(String script, List<ExpectedBinding> bindings) {}
    record PlaygroundScript(String source, Map<String, Object> bindings, ComputeMode mode) {}
    record PlaygroundSource(String script, List<ExpectedBinding> bindings, ComputeMode mode) {}
    record Pdf(Document document, Map<String, Object> bindings) {}
    record Blocks(List<BlockDefinition> blocks) {}

    private WorkerProtocol() {}

    static <T> T read(SocketChannel socket, Class<T> type) throws IOException {
        var input = new DataInputStream(Channels.newInputStream(socket));
        int size = input.readInt();
        if (size < 1 || size > MAX_MESSAGE_BYTES) throw new IOException("Invalid worker message size");
        byte[] bytes = input.readNBytes(size);
        if (bytes.length != size) throw new EOFException("Incomplete worker message");
        return JSON.readValue(bytes, type);
    }

    static void write(SocketChannel socket, Object message) throws IOException {
        var bytes = JSON.writeValueAsBytes(message);
        if (bytes.length > MAX_MESSAGE_BYTES) throw new IOException("Worker message exceeds its size limit");
        var output = new DataOutputStream(Channels.newOutputStream(socket));
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    static void close(SocketChannel socket) {
        try {
            socket.close();
        } catch (IOException ignored) {
            // Closing the connection only matters to unblock the request.
        }
    }
}
