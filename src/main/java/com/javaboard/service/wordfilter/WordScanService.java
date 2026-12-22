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
import java.util.function.Predicate;

/**
 * Searches everything already saved (post titles and texts, comments, nicknames, greetings; {@link WordScanSource}
 * beans) for the words the administrator types (at most {@value #MAX_WORDS}, each at least {@value #MIN_WORD_LENGTH}
 * characters, compared like banned words: case and width ignored), not the banned-word lists. It runs in the background, one search
 * at a time, reading a page at a time ({@link WordScanPages}); the admin screen asks for its progress. It only finds:
 * nothing is changed, and the result is kept in memory until the next search (or a restart), not stored.
 */
@Service
public class WordScanService {

    /** The most hits shown; the search stops there. */
    public static final int MAX_HITS = 200;
    /** The most words one search may have. */
    public static final int MAX_WORDS = 10;
    /** The fewest characters a word may have. */
    public static final int MIN_WORD_LENGTH = 2;
    /** The most characters a word may have. */
    static final int MAX_WORD_LENGTH = 50;

    private static final Logger log = LoggerFactory.getLogger(WordScanService.class);

    private final List<WordScanSource> sources;
    private final DisplayTime displayTime;
    private final ClosedTextReaders readers;
    private Run current;

    public WordScanService(List<WordScanSource> sources, DisplayTime displayTime, ClosedTextReaders readers) {
        this.sources = sources.stream().sorted(Comparator.comparingInt(WordScanSource::order)).toList();
        this.displayTime = displayTime;
        this.readers = readers;
    }

    /** The kinds that can be searched, in the screen's order. */
    public List<WordScanKind> kinds() {
        return sources.stream().map(source -> new WordScanKind(source.kind(), source.label())).toList();
    }

    /**
     * Starts a search of the chosen kinds for the typed words in the background (400 on {@code words} or {@code kinds}
     * when they do not fit, 409 while another search runs) and returns how it stands. Closed texts are found only for an
     * administrator who may read them ({@link ClosedTextReaders}).
     */
    public WordScanResult start(String typed, Collection<String> kinds) {
        return start(typed, kinds, readers.ofCurrentAdmin());
    }

    private synchronized WordScanResult start(String typed, Collection<String> kinds, Predicate<Long> readable) {
        var words = words(typed);
        var chosen = chosen(kinds);
        if (current != null && current.running) {
            throw new BusinessException(HttpStatus.CONFLICT, "다른 찾기가 진행 중입니다. 끝난 뒤에 다시 해 주세요.");
        }
        var run = new Run(chosen, words, Instant.now(), readable);
        current = run;
        Thread.ofVirtual().name("word-scan").start(() -> scan(run));
        return run.result(readable);
    }

    /** How the last search stands (not running, nothing found, when there has been none), as far as the one who asks may read. */
    public WordScanResult status() {
        return status(readers.ofCurrentAdmin());
    }

    private synchronized WordScanResult status(Predicate<Long> readable) {
        return current == null ? new WordScanResult(false, "", List.of(), List.of(), false, "", null) : current.result(readable);
    }

    private void scan(Run run) {
        try {
            var matcher = WordMatcher.of(run.words, List.of());
            for (var source : run.sources) {
                var index = run.begin(source);
                source.scan(item -> {
                    var hit = !run.shows(item.closedBoardId()) ? null
                            : matcher.locate(item.text()).map(found -> hit(source, item, found)).orElse(null);
                    return run.looked(index, hit);
                });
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

    /** The typed words (comma or line separated), trimmed and without repeats. */
    private static List<String> words(String typed) {
        var words = new LinkedHashSet<String>();
        for (var word : (typed == null ? "" : typed).split("[,\\n]")) {
            var trimmed = word.strip();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (trimmed.codePointCount(0, trimmed.length()) < MIN_WORD_LENGTH
                    || trimmed.codePointCount(0, trimmed.length()) > MAX_WORD_LENGTH) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "words",
                        "단어는 " + MIN_WORD_LENGTH + "~" + MAX_WORD_LENGTH + "글자로 입력하세요: " + trimmed);
            }
            words.add(trimmed);
        }
        if (words.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "words", "찾을 단어를 입력하세요.");
        }
        if (words.size() > MAX_WORDS) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "words", "단어는 " + MAX_WORDS + "개까지 찾을 수 있습니다.");
        }
        return List.copyOf(words);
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

    private Found hit(WordScanSource source, WordScanItem item, WordMatcher.Located found) {
        var excerpt = found.excerpt();
        return new Found(new WordScanHit(source.label(), item.place(), item.title(), item.link(), found.word(), excerpt.before(),
                excerpt.found(), excerpt.after(), displayTime.formatShort(item.at())), item.closedBoardId());
    }

    /** A hit and the board whose managers alone may see it, if any. */
    private record Found(WordScanHit hit, Long closedBoardId) {

        boolean shownTo(Predicate<Long> readable) {
            return closedBoardId == null || readable.test(closedBoardId);
        }
    }

    /** One search: its counts and hits, changed by the search's thread and read by requests. */
    private final class Run {

        private final List<WordScanSource> sources;
        private final List<String> words;
        private final Instant startedAt;
        private final Predicate<Long> readable;
        private final List<String> labels = new ArrayList<>();
        private final List<Integer> counts = new ArrayList<>();
        private final List<Found> hits = new ArrayList<>();
        private volatile boolean running = true;
        private String failure;

        Run(List<WordScanSource> sources, List<String> words, Instant startedAt, Predicate<Long> readable) {
            this.sources = sources;
            this.words = words;
            this.startedAt = startedAt;
            this.readable = readable;
        }

        /** Whether the one who started the search may read the texts closed to all but this board's managers. */
        boolean shows(Long closedBoardId) {
            return closedBoardId == null || readable.test(closedBoardId);
        }

        synchronized int begin(WordScanSource source) {
            labels.add(source.label());
            counts.add(0);
            return counts.size() - 1;
        }

        /** Counts one item looked at and keeps its hit, if any; false once the most hits are found. */
        synchronized boolean looked(int index, Found hit) {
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

        synchronized WordScanResult result(Predicate<Long> readable) {
            var looked = new ArrayList<WordScanResult.Looked>();
            for (var i = 0; i < labels.size(); i++) {
                looked.add(new WordScanResult.Looked(labels.get(i), counts.get(i)));
            }
            return new WordScanResult(running, String.join(", ", words), looked,
                    hits.stream().filter(found -> found.shownTo(readable)).map(Found::hit).toList(), hits.size() >= MAX_HITS,
                    displayTime.formatMinutes(startedAt), failure);
        }
    }
}
