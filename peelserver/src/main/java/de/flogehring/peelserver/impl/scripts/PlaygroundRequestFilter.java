package de.flogehring.peelserver.impl.scripts;

import de.flogehring.peelserver.api.error.ApiErrorResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UriUtils;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.concurrent.Semaphore;

/** Enforce request limits even when no Content-Length is supplied (e.g. chunked requests). */
@Component
public class PlaygroundRequestFilter extends OncePerRequestFilter {
    private final ObjectMapper mapper;
    private final Semaphore publicRequests = new Semaphore(8);
    private final Semaphore personalRequests = new Semaphore(8);

    public PlaygroundRequestFilter(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = path(request);
        return !(path.startsWith("/api/playground/") || path.startsWith("/api/me/playground/"));
    }

    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        response.setHeader("Cache-Control", "no-store");
        if (!request.getMethod().equals("POST") && !request.getMethod().equals("PUT")) {
            chain.doFilter(request, response);
            return;
        }
        boolean publicRequest = path(request).startsWith("/api/playground/");
        int maxBytes = publicRequest ? 128 * 1024 : 512 * 1024;
        var slots = publicRequest ? publicRequests : personalRequests;
        if (!slots.tryAcquire()) {
            error(response, 503, "worker_busy", "Playground is busy. Try again shortly.");
            return;
        }
        try {
            if (request.getContentLengthLong() > maxBytes) {
                error(response, 413, "playground_input_too_large", "Playground request is too large.");
                return;
            }
            byte[] body = request.getInputStream().readNBytes(maxBytes + 1);
            if (body.length > maxBytes) {
                error(response, 413, "playground_input_too_large", "Playground request is too large.");
                return;
            }
            chain.doFilter(new HttpServletRequestWrapper(request) {
                @Override public ServletInputStream getInputStream() {
                    var input = new ByteArrayInputStream(body);
                    return new ServletInputStream() {
                        @Override public boolean isFinished() { return input.available() == 0; }
                        @Override public boolean isReady() { return true; }
                        @Override public void setReadListener(ReadListener listener) {
                            throw new UnsupportedOperationException("Synchronous JSON requests only");
                        }
                        @Override public int read() { return input.read(); }
                        @Override public int read(byte[] b, int off, int len) { return input.read(b, off, len); }
                    };
                }
            }, response);
        } finally {
            slots.release();
        }
    }

    private static String path(HttpServletRequest request) {
        String raw = request.getRequestURI().substring(request.getContextPath().length());
        try { return UriUtils.decode(raw, java.nio.charset.StandardCharsets.UTF_8); }
        catch (IllegalArgumentException ignored) { return raw; }
    }

    private void error(HttpServletResponse response, int status, String code, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        mapper.writeValue(response.getWriter(), ApiErrorResponse.of(code, message));
    }
}
