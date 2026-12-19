package com.javaboard.service.search;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Whether two-letter search words are allowed. Search finds each word with {@code LIKE '%word%'}; the default
 * {@code pg_trgm} indexes (V35) only serve words of three letters or more, so a shorter word reads every post and
 * comment. With the PostgreSQL extension {@code pg_bigm} and its indexes (V56, INSTALL.md) two-letter words use an
 * index too. Two letters are allowed only when the administrator turns on {@value #KEY} (group "방문자·검색", off by
 * default) and this server finds the extension and its three indexes; otherwise every word needs three letters. The
 * check is two small catalog queries, kept {@value #CHECK_MINUTES} minutes and done again when the setting is saved.
 * Not PostgreSQL (H2 in tests): never found.
 */
@Component
public class BigramSearch implements SiteSettingDefinitions {

    public static final String KEY = "search.bigram_enabled";
    public static final int SHORT_WORD = 2;
    public static final int USUAL_WORD = 3;
    static final int CHECK_MINUTES = 10;
    static final List<String> INDEXES = List.of("idx_articles_title_bigm", "idx_articles_content_bigm",
            "idx_article_comments_content_bigm");

    /** What the check found. */
    public enum Found {
        READY("설치됨(확장과 색인 있음)"), NO_INDEXES("확장은 있지만 색인이 없음(INSTALL.md의 색인 만들기 실행)"),
        NOT_INSTALLED("설치 안 됨");

        private final String label;

        Found(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    private record Check(Found found, Instant at) {
    }

    private final JdbcTemplate jdbc;
    private final CachedSetting<Boolean> enabled;
    private final AtomicReference<Check> last = new AtomicReference<>();

    public BigramSearch(JdbcTemplate jdbc, SiteSettingRepository settings,
                        @Value("${javaboard.board.settings-cache-ttl:60s}") Duration settingsCacheTtl) {
        this.jdbc = jdbc;
        this.enabled = new CachedSetting<>(settings, KEY, value -> Optional.of(Boolean.parseBoolean(value.trim())),
                false, settingsCacheTtl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.BOARD;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.bool(KEY, false,
                "두 글자 검색 사용 (DB에 pg_bigm을 설치한 경우만 켬. 서버가 설치를 확인해야 쓰이고, 아니면 검색어는 낱말마다 3글자 이상."
                        + " 확인 결과는 시스템 상태 화면)"));
    }

    public boolean enabled() {
        return enabled.get();
    }

    /** The extension and its indexes as last checked (at most {@value #CHECK_MINUTES} minutes old). */
    public Found found() {
        var check = last.get();
        if (check == null || check.at().isBefore(Instant.now().minus(Duration.ofMinutes(CHECK_MINUTES)))) {
            check = new Check(look(), Instant.now());
            last.set(check);
        }
        return check.found();
    }

    /** Two-letter words are searched. */
    public boolean usable() {
        return enabled() && found() == Found.READY;
    }

    /** The fewest letters a search word needs. */
    public int minWordLength() {
        return usable() ? SHORT_WORD : USUAL_WORD;
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (KEY.equals(event.key())) {
            enabled.evict();
            last.set(null);
        }
    }

    private Found look() {
        try {
            var extension = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM pg_extension WHERE extname = 'pg_bigm'", Integer.class);
            if (extension == null || extension == 0) {
                return Found.NOT_INSTALLED;
            }
            var indexes = jdbc.queryForObject("SELECT COUNT(*) FROM pg_indexes WHERE schemaname = current_schema()"
                    + " AND indexname IN (?, ?, ?)", Integer.class, INDEXES.toArray());
            return indexes != null && indexes == INDEXES.size() ? Found.READY : Found.NO_INDEXES;
        } catch (DataAccessException notPostgres) {
            return Found.NOT_INSTALLED;
        }
    }
}
