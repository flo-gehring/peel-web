package de.flogehring.peelserver.impl.run;

/** Selected exclusively by the server, never by an HTTP request field. */
public enum ComputeMode {
    PROJECT, PUBLIC_PLAYGROUND, PERSONAL_PLAYGROUND;

    public boolean isPlayground() {
        return this != PROJECT;
    }

    public long outputLimit() {
        return switch (this) {
            case PROJECT -> 16L * 1024 * 1024;
            case PUBLIC_PLAYGROUND -> 512L * 1024;
            case PERSONAL_PLAYGROUND -> 2L * 1024 * 1024;
        };
    }
}
