package com.javaboard.service.board;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * The order of a post's comments on every board, site setting {@value #KEY}: {@value #OLDEST} (first written on top,
 * the default) or {@value #NEWEST} (latest on top). Replies stay under their comment, oldest first.
 */
@Component
public class CommentOrder implements SiteSettingDefinitions {

    public static final String KEY = "comment.order";
    public static final String OLDEST = "oldest";
    public static final String NEWEST = "newest";

    private final CachedSetting<Boolean> newestFirst;

    public CommentOrder(SiteSettingRepository settings,
                        @Value("${javaboard.board.settings-cache-ttl:60s}") Duration settingsCacheTtl) {
        this.newestFirst = new CachedSetting<>(settings, KEY,
                value -> Optional.of(NEWEST.equalsIgnoreCase(value.strip())), false, settingsCacheTtl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.BOARD;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.choice(KEY, OLDEST, "댓글 정렬 (작성일 기준, 답글은 그 댓글 아래)", List.of(
                new SiteSettingDefinition.Choice(OLDEST, "먼저 쓴 댓글부터(기본)"),
                new SiteSettingDefinition.Choice(NEWEST, "최근 쓴 댓글부터"))));
    }

    /** Latest comments on top. */
    public boolean newestFirst() {
        return newestFirst.get();
    }

    /** The order of the comments that are not replies. */
    public Sort threads() {
        return Sort.by(newestFirst() ? Sort.Direction.DESC : Sort.Direction.ASC, "id");
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (KEY.equals(event.key())) {
            newestFirst.evict();
        }
    }
}
