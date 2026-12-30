package de.flogehring.peelserver.impl.run;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** A bounded child process for calculations that must not exhaust the shared worker JVM. */
final class ChildComputeProcess {
    static final tools.jackson.databind.json.JsonMapper JSON = ComputeJson.mapper();
    static final int RESOURCE_LIMIT_EXIT = 2;
    static final class OutputLimitException extends IOException {}
    private ChildComputeProcess() {}

    static <T> T run(Object input, Class<T> output, Class<?> entryPoint, String option,
                     long timeoutMs, long maxBytes, String operation) {
        try (var exchange = new Exchange(Files.createTempDirectory("peel-compute-"))) {
            JSON.writeValue(exchange.input().toFile(), input);
            var builder = new ProcessBuilder(command(exchange, entryPoint, option))
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD);
            builder.environment().clear();
            Process process = builder.start();
            try {
                if (!process.waitFor(timeoutMs, TimeUnit.MILLISECONDS))
                    throw new BindingInputException(operation + "_timeout", "PEEL computation exceeded its time limit.",
                            Map.of("timeoutMs", timeoutMs));
                if (process.exitValue() == RESOURCE_LIMIT_EXIT
                        || (Files.exists(exchange.output()) && Files.size(exchange.output()) > maxBytes))
                    throw new BindingInputException(operation + "_resource_limit", "PEEL computation exceeded its resource limit.", Map.of());
                if (process.exitValue() != 0) throw new IllegalStateException("PEEL compute process failed");
                return JSON.readValue(exchange.output().toFile(), output);
            } finally {
                if (process.isAlive()) {
                    process.destroyForcibly();
                    process.onExit().join();
                }
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "PEEL computation was interrupted.");
        } catch (IOException exception) {
            throw new IllegalStateException("Could not communicate with PEEL compute process", exception);
        }
    }

    static void writeBounded(Path path, Object result, long maxBytes) throws IOException {
        // Stop serialization before an oversized trace can fill the shared temporary filesystem.
        try (var file = Files.newOutputStream(path)) {
            var bounded = new OutputStream() {
                long remaining = maxBytes;
                boolean exceeded;
                @Override public void write(int value) throws IOException {
                    if (remaining < 1) { exceeded = true; throw new IOException("Output limit"); }
                    remaining--;
                    file.write(value);
                }
                @Override public void write(byte[] bytes, int offset, int length) throws IOException {
                    if (length > remaining) { exceeded = true; throw new IOException("Output limit"); }
                    remaining -= length;
                    file.write(bytes, offset, length);
                }
            };
            try {
                JSON.writeValue(bounded, result);
            } finally {
                if (bounded.exceeded) throw new OutputLimitException();
            }
        }
    }

    private static List<String> command(Exchange exchange, Class<?> entryPoint, String option) throws IOException {
        var executable = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        var command = new ArrayList<>(List.of(executable, "-Xmx128m", "-XX:ActiveProcessorCount=2"));
        String testClasspath = System.getProperty("peel.worker.classpath");
        String classpath = testClasspath == null ? System.getProperty("java.class.path") : testClasspath;
        if (testClasspath == null && !classpath.contains(java.io.File.pathSeparator) && classpath.endsWith(".jar")) {
            command.addAll(List.of("-jar", classpath, option));
        } else {
            Files.writeString(exchange.arguments(), "-cp\n\"" + classpath.replace("\\", "\\\\").replace("\"", "\\\"")
                    + "\"\n" + entryPoint.getName());
            command.add("@" + exchange.arguments());
        }
        command.add(exchange.input().toString());
        command.add(exchange.output().toString());
        return command;
    }

    private record Exchange(Path directory) implements AutoCloseable {
        Path input() { return directory.resolve("input.json"); }
        Path output() { return directory.resolve("output.json"); }
        Path arguments() { return directory.resolve("java.args"); }
        @Override public void close() throws IOException {
            Files.deleteIfExists(input());
            Files.deleteIfExists(output());
            Files.deleteIfExists(arguments());
            Files.deleteIfExists(directory);
        }
    }
}
