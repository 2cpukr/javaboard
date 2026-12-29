package com.javaboard.service.board.comment;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The {@link SiteCommentWriter}s by the key their comments keep. */
@Component
public class SiteCommentWriters {

    private static final String GONE = "사이트";

    private final Map<String, SiteCommentWriter> writers;

    public SiteCommentWriters(List<SiteCommentWriter> writers) {
        this.writers = writers.stream().collect(Collectors.toMap(SiteCommentWriter::key, Function.identity()));
    }

    /** The writer's name now; {@value #GONE} for one the site no longer has. */
    public String name(String key) {
        var writer = writers.get(key);
        return writer == null ? GONE : writer.name();
    }

    /** What the writer tells about itself; empty for one the site no longer has. */
    public List<String> rules(String key) {
        var writer = writers.get(key);
        return writer == null ? List.of() : writer.rules();
    }
}
