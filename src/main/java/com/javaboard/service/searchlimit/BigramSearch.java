package com.javaboard.service.searchlimit;

import com.javaboard.service.common.KeptValue;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.List;

/**
 * How long the longest word of a post search has to be. Search finds each word with {@code LIKE '%word%'}; the default
 * {@code pg_trgm} indexes (V35) only serve words of three letters or more, so a search of shorter words alone reads every
 * post and comment (next to a longer one they are looked for in the posts found with it, {@code PostSearch}). With the
 * PostgreSQL extension {@code pg_bigm} and its indexes (V56, INSTALL.md) two-letter words use an index too. Two letters are
 * enough only when the administrator turns on {@value #KEY} (group "방문자·검색", off by
 * default) and this server finds the extension and its three indexes; otherwise one word needs three letters. The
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
    private static final SiteSettingDefinition SETTING = SiteSettingDefinition.bool(KEY, false,
            "두 글자 검색 사용 (DB에 pg_bigm을 설치한 경우만 켬. 서버가 설치를 확인해야 쓰이고, 아니면 검색어에 3글자 이상인"
                    + " 낱말이 하나는 있어야 함. 확인 결과는 시스템 상태 화면)");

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

    private final JdbcTemplate jdbc;
    private final CachedSetting<Boolean> enabled;
    private final KeptValue<Found> found = new KeptValue<>(Duration.ofMinutes(CHECK_MINUTES));

    public BigramSearch(JdbcTemplate jdbc, SettingCache settings) {
        this.jdbc = jdbc;
        this.enabled = settings.flag(SETTING);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.BOARD;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SETTING);
    }

    public boolean enabled() {
        return enabled.get();
    }

    /** The extension and its indexes as last checked (at most {@value #CHECK_MINUTES} minutes old). */
    public Found found() {
        return found.get(this::look);
    }

    /** Two-letter words have an index. */
    public boolean usable() {
        return enabled() && found() == Found.READY;
    }

    /** The fewest letters one word of a search needs: those the indexes find. */
    public int minWordLength() {
        return usable() ? SHORT_WORD : USUAL_WORD;
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (KEY.equals(event.key())) {
            enabled.evict();
            found.clear();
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
