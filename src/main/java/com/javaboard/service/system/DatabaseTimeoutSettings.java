package com.javaboard.service.system;

import com.javaboard.config.DatabaseTimeouts;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.List;

/**
 * The site settings behind {@link DatabaseTimeouts}: {@value #STATEMENT_KEY} (seconds a statement may run, 30) and
 * {@value #LOCK_KEY} (seconds it may wait for a lock, 10); 0 = no limit. They are handed to the connections at
 * start-up, at once on this server when saved, and within {@code javaboard.db.timeout-refresh} (1 minute) on the
 * other servers of a site with several. The connections cannot read the settings themselves: reading one needs a
 * connection.
 */
@Component
public class DatabaseTimeoutSettings implements SiteSettingDefinitions {

    public static final String STATEMENT_KEY = "db.statement_timeout_seconds";
    public static final String LOCK_KEY = "db.lock_timeout_seconds";
    static final NumberSetting STATEMENT = new NumberSetting(STATEMENT_KEY, 30, 0, 3600);
    static final NumberSetting LOCK = new NumberSetting(LOCK_KEY, 10, 0, 600);

    private final DatabaseTimeouts timeouts;
    private final CachedSetting<Integer> statement;
    private final CachedSetting<Integer> lock;

    public DatabaseTimeoutSettings(DatabaseTimeouts timeouts, SettingCache settings,
                                   @Value("${javaboard.db.settings-cache-ttl:30s}") Duration ttl) {
        this.timeouts = timeouts;
        this.statement = settings.number(STATEMENT, ttl);
        this.lock = settings.number(LOCK, ttl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.RATE_LIMIT;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                STATEMENT.definition("DB 쿼리 시간 제한(초): 쿼리 하나가 이보다 오래 돌면 DB가 그 쿼리만 취소합니다(그 요청은 오류, "
                        + "오류 기록에 남음). 느린 쿼리가 DB 연결을 모두 잡아 사이트가 멈추는 것을 막습니다. 0이면 제한 없음 "
                        + "(PostgreSQL, 저장하면 바로 적용)", "DB 쿼리 시간 제한은 0~3600 사이의 정수(초)로 입력하세요."),
                LOCK.definition("DB 잠금 대기 제한(초): 다른 작업이 잡은 잠금을 이보다 오래 기다리면 DB가 그 쿼리만 취소합니다. "
                        + "0이면 제한 없음 (PostgreSQL, 저장하면 바로 적용)", "DB 잠금 대기 제한은 0~600 사이의 정수(초)로 입력하세요."));
    }

    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(fixedDelayString = "${javaboard.db.timeout-refresh:1m}", initialDelayString = "${javaboard.db.timeout-refresh:1m}")
    @JobLabel("DB 쿼리 시간 제한 설정 읽기")
    public void apply() {
        timeouts.use(new DatabaseTimeouts.Limits(Duration.ofSeconds(statement.get()), Duration.ofSeconds(lock.get())));
    }

    /** A saved limit applies at once (its kept value is emptied here too: listeners run in no set order). */
    @TransactionalEventListener(fallbackExecution = true)
    public void onSaved(SiteSettingChangedEvent event) {
        if (STATEMENT_KEY.equals(event.key()) || LOCK_KEY.equals(event.key())) {
            statement.evict();
            lock.evict();
            apply();
        }
    }
}
