package de.flogehring.peelserver.impl.run;

/** Selected exclusively by the server, never by an HTTP request field. */
public enum ComputeMode {
    PROJECT(new ScriptInputLimits(64 * 1024, 256 * 1024, 256, 64 * 1024), 0, 0, 0, 16L * 1024 * 1024),
    PUBLIC_PLAYGROUND(new ScriptInputLimits(16 * 1024, 16 * 1024, 64, 16 * 1024), 16, 32 * 1024, 128 * 1024, 512L * 1024),
    PERSONAL_PLAYGROUND(new ScriptInputLimits(64 * 1024, 256 * 1024, 256, 64 * 1024), 32, 128 * 1024, 512 * 1024, 2L * 1024 * 1024);

    private final ScriptInputLimits inputLimits;
    private final int bindingDepth;
    private final int bindingBytes;
    private final int requestBytes;
    private final long outputLimit;

    ComputeMode(ScriptInputLimits inputLimits, int bindingDepth, int bindingBytes, int requestBytes, long outputLimit) {
        this.inputLimits = inputLimits;
        this.bindingDepth = bindingDepth;
        this.bindingBytes = bindingBytes;
        this.requestBytes = requestBytes;
        this.outputLimit = outputLimit;
    }

    public ScriptInputLimits inputLimits() { return inputLimits; }
    int bindingDepth() { return bindingDepth; }
    int bindingBytes() { return bindingBytes; }
    public int requestBytes() { return requestBytes; }
    long runDeadline(long configuredTimeout) { return isPlayground() ? Math.min(configuredTimeout, 5000) : configuredTimeout; }
    long analysisDeadline() { return 3000; }

    PeelScriptWorker.Limits executionLimits(PeelScriptWorker.Limits configured) {
        if (!isPlayground()) return configured;
        return this == PUBLIC_PLAYGROUND
                ? new PeelScriptWorker.Limits(Math.min(configured.timeoutMs(), 4000), Math.min(configured.maxSteps(), 25000),
                Math.min(configured.maxDepth(), 32), Math.min(configured.maxTraceUnits(), 100000), configured.maxValueSize())
                : new PeelScriptWorker.Limits(Math.min(configured.timeoutMs(), 4000), configured.maxSteps(),
                configured.maxDepth(), configured.maxTraceUnits(), configured.maxValueSize());
    }

    public boolean isPlayground() {
        return this != PROJECT;
    }

    public long outputLimit() {
        return outputLimit;
    }
}
