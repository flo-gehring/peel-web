package de.flogehring.peelserver.api.error;

public class ApiRequestException extends RuntimeException {
    private final int status;
    private final String code;
    private final long retryAfter;

    public ApiRequestException(int status, String code, String message) {
        this(status, code, message, 0);
    }

    public ApiRequestException(int status, String code, String message, long retryAfter) {
        super(message);
        this.status = status;
        this.code = code;
        this.retryAfter = retryAfter;
    }

    public int status() {
        return status;
    }

    public String code() {
        return code;
    }

    public long retryAfter() {
        return retryAfter;
    }
}
