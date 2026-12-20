package com.javaboard.service.wordfilter;

import com.javaboard.dto.wordfilter.WordScanHit;
import com.javaboard.dto.wordfilter.WordScanResult;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Searches what is already saved (posts, comments, nicknames; {@link WordScanSource} beans) for the banned words now
 * listed, so the administrator can see what was written before a word was added. It only finds: nothing is changed or
 * stored, and one search runs at a time.
 */
@Service
public class WordScanService {

    /** The most hits shown; the search stops there. */
    public static final int MAX_HITS = 200;

    private final List<WordScanSource> sources;
    private final WordFilter wordFilter;
    private final DisplayTime displayTime;
    private final AtomicBoolean running = new AtomicBoolean();

    public WordScanService(List<WordScanSource> sources, WordFilter wordFilter, DisplayTime displayTime) {
        this.sources = sources.stream().sorted(Comparator.comparingInt(WordScanSource::order)).toList();
        this.wordFilter = wordFilter;
        this.displayTime = displayTime;
    }

    /** The kinds that can be searched, in the screen's order. */
    public List<WordScanKind> kinds() {
        return sources.stream().map(source -> new WordScanKind(source.kind(), source.label(), source.list().title())).toList();
    }

    /** Searches the chosen kinds (400 when none or an unknown one is chosen, 409 while another search runs). */
    @Transactional(readOnly = true)
    public WordScanResult scan(Collection<String> kinds) {
        var chosen = chosen(kinds);
        if (!running.compareAndSet(false, true)) {
            throw new BusinessException(HttpStatus.CONFLICT, "다른 찾기가 진행 중입니다. 잠시 뒤에 다시 해 주세요.");
        }
        try {
            var allowed = wordFilter.words(WordFilterList.ALLOWED);
            var looked = new ArrayList<WordScanResult.Looked>();
            var hits = new ArrayList<WordScanHit>();
            for (var source : chosen) {
                var matcher = WordMatcher.of(wordFilter.words(source.list()), allowed);
                var count = matcher.banned().isEmpty() ? 0 : source.scan(item -> {
                    matcher.locate(item.text()).ifPresent(found -> hits.add(hit(source, item, found)));
                    return hits.size() < MAX_HITS;
                });
                looked.add(new WordScanResult.Looked(source.label(), count));
                if (hits.size() >= MAX_HITS) {
                    break;
                }
            }
            return new WordScanResult(looked, hits, hits.size() >= MAX_HITS);
        } finally {
            running.set(false);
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
}
