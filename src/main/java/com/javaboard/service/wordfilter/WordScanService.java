package com.javaboard.service.wordfilter;

import com.javaboard.dto.wordfilter.WordScanHit;
import com.javaboard.dto.wordfilter.WordScanResult;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.settings.DisplayTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Searches everything already saved (posts, comments, nicknames; {@link WordScanSource} beans) for the banned words now
 * listed, so the administrator can see what was written before a word was added. It runs in the background, one search
 * at a time, reading a page at a time ({@link WordScanPages}); the admin screen asks for its progress. It only finds:
 * nothing is changed, and the result is kept in memory until the next search (or a restart), not stored.
 */
@Service
public class WordScanService {

    /** The most hits shown; the search stops there. */
    public static final int MAX_HITS = 200;

    private static final Logger log = LoggerFactory.getLogger(WordScanService.class);

    private final List<WordScanSource> sources;
    private final WordFilter wordFilter;
    private final DisplayTime displayTime;
    private Run current;

    public WordScanService(List<WordScanSource> sources, WordFilter wordFilter, DisplayTime displayTime) {
        this.sources = sources.stream().sorted(Comparator.comparingInt(WordScanSource::order)).toList();
        this.wordFilter = wordFilter;
        this.displayTime = displayTime;
    }

    /** The kinds that can be searched, in the screen's order. */
    public List<WordScanKind> kinds() {
        return sources.stream().map(source -> new WordScanKind(source.kind(), source.label(), source.list().title())).toList();
    }

    /**
     * Starts a search of the chosen kinds in the background (400 when none or an unknown one is chosen, 409 while
     * another search runs) and returns how it stands.
     */
    public synchronized WordScanResult start(Collection<String> kinds) {
        var chosen = chosen(kinds);
        if (current != null && current.running) {
            throw new BusinessException(HttpStatus.CONFLICT, "다른 찾기가 진행 중입니다. 끝난 뒤에 다시 해 주세요.");
        }
        var run = new Run(chosen, Instant.now());
        current = run;
        Thread.ofVirtual().name("word-scan").start(() -> scan(run));
        return run.result();
    }

    /** How the last search stands (not running, nothing found, when there has been none). */
    public synchronized WordScanResult status() {
        return current == null ? new WordScanResult(false, List.of(), List.of(), false, "", null) : current.result();
    }

    private void scan(Run run) {
        try {
            var allowed = wordFilter.words(WordFilterList.ALLOWED);
            for (var source : run.sources) {
                var matcher = WordMatcher.of(wordFilter.words(source.list()), allowed);
                var index = run.begin(source);
                if (!matcher.banned().isEmpty()) {
                    source.scan(item -> {
                        var hit = matcher.locate(item.text()).map(found -> hit(source, item, found)).orElse(null);
                        return run.looked(index, hit);
                    });
                }
                if (run.isFull()) {
                    break;
                }
            }
            run.finish(null);
        } catch (RuntimeException e) {
            log.warn("Word scan failed", e);
            run.finish("찾는 중에 오류가 났습니다. 잠시 뒤에 다시 해 주세요.");
        }
    }

    private List<WordScanSource> chosen(Collection<String> kinds) {
        var wanted = new LinkedHashSet<>(kinds == null ? List.<String>of() : kinds);
        if (wanted.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "kinds", "무엇에서 찾을지 하나 이상 고르세요.");
        }
        var chosen = sources.stream().filter(source -> wanted.contains(source.kind())).toList();
        if (chosen.size() != wanted.size()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "kinds", "찾을 수 없는 종류입니다.");
        }
        return chosen;
    }

    private WordScanHit hit(WordScanSource source, WordScanItem item, WordMatcher.Located found) {
        var excerpt = found.excerpt();
        return new WordScanHit(source.label(), item.place(), item.title(), item.link(), found.word(), excerpt.before(),
                excerpt.found(), excerpt.after(), displayTime.formatShort(item.at()));
    }

    /** One search: its counts and hits, changed by the search's thread and read by requests. */
    private final class Run {

        private final List<WordScanSource> sources;
        private final Instant startedAt;
        private final List<String> labels = new ArrayList<>();
        private final List<Integer> counts = new ArrayList<>();
        private final List<WordScanHit> hits = new ArrayList<>();
        private volatile boolean running = true;
        private String failure;

        Run(List<WordScanSource> sources, Instant startedAt) {
            this.sources = sources;
            this.startedAt = startedAt;
        }

        synchronized int begin(WordScanSource source) {
            labels.add(source.label());
            counts.add(0);
            return counts.size() - 1;
        }

        /** Counts one item looked at and keeps its hit, if any; false once the most hits are found. */
        synchronized boolean looked(int index, WordScanHit hit) {
            counts.set(index, counts.get(index) + 1);
            if (hit != null) {
                hits.add(hit);
            }
            return hits.size() < MAX_HITS;
        }

        synchronized boolean isFull() {
            return hits.size() >= MAX_HITS;
        }

        synchronized void finish(String failure) {
            this.failure = failure;
            running = false;
        }

        synchronized WordScanResult result() {
            var looked = new ArrayList<WordScanResult.Looked>();
            for (var i = 0; i < labels.size(); i++) {
                looked.add(new WordScanResult.Looked(labels.get(i), counts.get(i)));
            }
            return new WordScanResult(running, looked, List.copyOf(hits), hits.size() >= MAX_HITS,
                    displayTime.formatMinutes(startedAt), failure);
        }
    }
}
