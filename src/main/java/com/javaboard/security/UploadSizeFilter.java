package com.javaboard.security;

import com.javaboard.service.attachment.AttachmentLimits;
import com.javaboard.service.editor.EditorImageLimit;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collection;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Refuses an upload over the administrators' ceilings ({@link AttachmentLimits}) with 413 before any page or security
 * check reads it, without an error record: a request whose declared length is over the whole-request ceiling is not
 * read at all, and one whose file is over the one-file ceiling is refused once its parts are read (a picture of
 * the web editor goes by its own ceiling, {@link EditorImageLimit}). A multipart request
 * that does not say its length (browsers and the app always do) is refused with 411, since it could not be checked
 * before it is read. Runs right after {@link UncaughtErrorFilter}, before the CSRF check reads the form.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class UploadSizeFilter extends OncePerRequestFilter {

    /** Where the web editor sends its pictures (EditorImageController and the app's). */
    private static final Pattern EDITOR_IMAGES = Pattern.compile("(/api/v1)?/boards/[^/]+/images");

    private final AttachmentLimits limits;
    private final EditorImageLimit editorImages;
    private final SecurityProblemWriter problems;

    public UploadSizeFilter(AttachmentLimits limits, EditorImageLimit editorImages, SecurityProblemWriter problems) {
        this.limits = limits;
        this.editorImages = editorImages;
        this.problems = problems;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        var type = request.getContentType();
        return type == null || !type.toLowerCase(Locale.ROOT).startsWith("multipart/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long length = request.getContentLengthLong();
        if (length < 0) {
            problems.write(request, response, HttpStatus.LENGTH_REQUIRED, "올리는 크기를 알 수 없습니다.");
            return;
        }
        if (length > limits.requestMaxBytes()) {
            problems.write(request, response, HttpStatus.CONTENT_TOO_LARGE, limits.requestTooLarge());
            return;
        }
        long max = EDITOR_IMAGES.matcher(request.getServletPath()).matches() ? editorImages.maxBytes() : limits.serverMaxBytes();
        if (anyFileOver(max, request)) {
            problems.write(request, response, HttpStatus.CONTENT_TOO_LARGE, AttachmentLimits.fileTooLarge(max));
            return;
        }
        chain.doFilter(request, response);
    }

    /** Reads the parts (kept for the page); one the server cannot read is left for the page's own handling. */
    private boolean anyFileOver(long max, HttpServletRequest request) {
        Collection<Part> parts;
        try {
            parts = request.getParts();
        } catch (IOException | ServletException | IllegalStateException unreadable) {
            return false;
        }
        return parts.stream().anyMatch(part -> part.getSubmittedFileName() != null && part.getSize() > max);
    }
}
