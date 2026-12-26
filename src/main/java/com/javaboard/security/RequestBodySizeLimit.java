package com.javaboard.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Refuses a request body larger than {@value #MAX_KEY} bytes ({@value #DEFAULT_MAX_BYTES} by default) before it is read
 * into memory, so a bot cannot exhaust the heap by sending (or holding open) a few large requests at once. The site's
 * throttling counts requests, not bytes, and only blocks a client after it has gone over, so it does not stop this:
 * the body of the request that goes over is read first. The MCP endpoints read the raw body into a String, and the
 * app and site endpoints bind JSON, all with no ceiling of their own; nginx's {@code client_max_body_size} caps one
 * request, but several just under it, read at once, still fill the heap.
 * <p>
 * A request that declares a larger length is answered 413 at once, without reading it. One that does not declare its
 * length, or declares less than it sends, is read through a stream that stops at the ceiling and throws
 * {@link BodyTooLargeException} ({@link UncaughtErrorFilter} answers 413, with no error record). Multipart uploads have
 * their own, higher ceilings ({@link UploadSizeFilter}) and are left alone; so is the admin area, behind a signed-in
 * administrator rather than a bot, where large settings are saved. Runs right after the upload size filter.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 2)
public class RequestBodySizeLimit extends OncePerRequestFilter {

    public static final String MAX_KEY = "javaboard.request.max-body-bytes";
    public static final String TOO_LARGE = "요청 본문이 너무 큽니다.";
    /** 2 MB: far above any JSON-RPC message, app request or text post, far below what fills the heap. */
    static final long DEFAULT_MAX_BYTES = 2L * 1024 * 1024;

    private final long maxBytes;
    private final SecurityProblemWriter problems;

    public RequestBodySizeLimit(SecurityProblemWriter problems, @Value("${" + MAX_KEY + ":2097152}") long maxBytes) {
        this.problems = problems;
        this.maxBytes = maxBytes > 0 ? maxBytes : DEFAULT_MAX_BYTES;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String type = request.getContentType();
        if (type != null && type.toLowerCase(Locale.ROOT).startsWith("multipart/")) {
            return true;
        }
        return AdminArea.contains(AdminArea.path(request));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long length = request.getContentLengthLong();
        if (length > maxBytes) {
            problems.write(request, response, HttpStatus.CONTENT_TOO_LARGE, TOO_LARGE);
            return;
        }
        chain.doFilter(length < 0 ? new CappedBody(request, maxBytes) : request, response);
    }

    /** Lets a request's body be read only up to {@code max} bytes; a byte past it throws {@link BodyTooLargeException}. */
    private static final class CappedBody extends HttpServletRequestWrapper {

        private final long max;

        CappedBody(HttpServletRequest request, long max) {
            super(request);
            this.max = max;
        }

        @Override
        public ServletInputStream getInputStream() throws IOException {
            var delegate = super.getInputStream();
            return new ServletInputStream() {
                private long read;

                private int counted(int value) {
                    if (value >= 0 && ++read > max) {
                        throw new BodyTooLargeException();
                    }
                    return value;
                }

                @Override
                public int read() throws IOException {
                    return counted(delegate.read());
                }

                @Override
                public int read(byte[] b, int off, int len) throws IOException {
                    int n = delegate.read(b, off, len);
                    if (n > 0 && (read += n) > max) {
                        throw new BodyTooLargeException();
                    }
                    return n;
                }

                @Override
                public boolean isFinished() {
                    return delegate.isFinished();
                }

                @Override
                public boolean isReady() {
                    return delegate.isReady();
                }

                @Override
                public void setReadListener(ReadListener readListener) {
                    delegate.setReadListener(readListener);
                }
            };
        }

        @Override
        public BufferedReader getReader() throws IOException {
            Charset charset = getCharacterEncoding() == null ? StandardCharsets.UTF_8
                    : Charset.forName(getCharacterEncoding());
            return new BufferedReader(new InputStreamReader(getInputStream(), charset));
        }
    }
}
