package com.javaboard.controller.visitor;

import com.javaboard.service.visitor.DailyMark;
import com.javaboard.service.visitor.VisitorAgent;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Answers what is counted once a day per browser by its {@link DailyMark} (banners, popups): a report the browser sends
 * by itself, and a click on its way to a link. Robots are given no mark and not counted.
 */
@Component
public class MarkedVisits {

    /** On the second try of a click: the browser was just given a mark. */
    private static final String MARKED = "marked";

    /** A click that is only followed: an administrator's preview. */
    private static final String UNCOUNTED = "again";

    private final DailyMark marks;

    public MarkedVisits(DailyMark marks) {
        this.marks = marks;
    }

    /** Counted by {@code count}: 204. Without a mark: 202 with one, and the browser reports once more ({@code today.js}). */
    public ResponseEntity<Void> report(HttpServletRequest request, HttpServletResponse response, Consumer<String> count) {
        if (robot(request)) {
            return ResponseEntity.noContent().build();
        }
        var mark = marks.of(request);
        if (mark.isEmpty()) {
            marks.give(request, response);
            return ResponseEntity.accepted().build();
        }
        count.accept(mark.get());
        return ResponseEntity.noContent().build();
    }

    /**
     * Sends a click on to its link. Without a mark the browser is given one and comes back to {@code address} (of this
     * site) once, to be counted; one that keeps no cookies then goes on uncounted.
     *
     * @param follow counts the click with the mark, or not when it is {@code null}, and says where it goes; empty: 404
     */
    public ResponseEntity<Void> click(HttpServletRequest request, HttpServletResponse response, String address,
                                      Function<String, Optional<String>> follow) {
        boolean uncounted = robot(request) || request.getParameter(UNCOUNTED) != null;
        var mark = uncounted ? Optional.<String>empty() : marks.of(request);
        var link = follow.apply(mark.orElse(null));
        if (link.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        if (mark.isPresent() || uncounted || request.getParameter(MARKED) != null) {
            return found(link.get());
        }
        marks.give(request, response);
        return found(request.getContextPath() + address + "?" + MARKED + "=true");
    }

    private static ResponseEntity<Void> found(String location) {
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(location))
                .cacheControl(CacheControl.noStore()).build();
    }

    private static boolean robot(HttpServletRequest request) {
        return VisitorAgent.isRobot(request.getHeader(HttpHeaders.USER_AGENT));
    }
}
