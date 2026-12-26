package com.javaboard.service.board.inquiry;

import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.service.common.KeptValue;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * How many questions wait for an answer on a board (답변 대기), the same for everyone who asks: the menu, the dashboard
 * and the link above the board's list. Counting looks at every question of the board, so the number is kept in server
 * memory for {@code javaboard.board.todo-cache-ttl} (30 s) and counted again as soon as this server changes one
 * ({@link InquiryTodo#forget}).
 */
@Component
public class InquiryCounts {

    private final ArticleSummaryRepository summaries;
    private final Duration ttl;
    private final Map<Long, KeptValue<Long>> kept = new ConcurrentHashMap<>();

    public InquiryCounts(ArticleSummaryRepository summaries, @Value("${javaboard.board.todo-cache-ttl:30s}") Duration ttl) {
        this.summaries = summaries;
        this.ttl = ttl;
    }

    public long waiting(Long boardId) {
        return kept.computeIfAbsent(boardId, board -> new KeptValue<>(ttl)).get(() -> summaries.countUnanswered(boardId));
    }

    void forget() {
        kept.values().forEach(KeptValue::clear);
    }
}
