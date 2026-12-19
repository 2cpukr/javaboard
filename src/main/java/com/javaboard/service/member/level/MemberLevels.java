package com.javaboard.service.member.level;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.domain.member.MemberLevel;
import com.javaboard.repository.member.MemberLevelRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * The member levels in use (V32 {@code member_levels}, 1 to the highest), kept in memory for
 * {@code javaboard.member.settings-cache-ttl} and dropped when they change. Level 1 is visitors and restricted
 * members, new members start at 2 and administrators always count as the highest. Templates reach it as
 * {@code @memberLevels} for the mark next to nicknames, shown while site setting {@value #SHOW_KEY} is on.
 */
@Component("memberLevels")
public class MemberLevels implements SiteSettingDefinitions {

    public static final String SHOW_KEY = "member.show_level";
    /** Visitors and members treated as visitors. */
    public static final int VISITOR = 1;
    /** New members (sign-up, SNS sign-up, added by an administrator). */
    public static final int NEW_MEMBER = 2;
    /** The highest level when none are stored yet. */
    public static final int DEFAULT_HIGHEST = 10;
    /** The most levels there may be (V32 CHECK). */
    public static final int LIMIT = 100;

    /** One level as shown: its number, name and icon address ({@code null} for none). */
    public record Level(int level, String name, String iconUrl) {
    }

    private record Cached(List<Level> levels, Instant until) {
    }

    private final MemberLevelRepository repository;
    private final LevelIconStore icons;
    private final CachedSetting<Boolean> shown;
    private final Duration ttl;
    private volatile Cached cached;

    public MemberLevels(MemberLevelRepository repository, LevelIconStore icons, SiteSettingRepository settings,
                        @Value("${javaboard.member.settings-cache-ttl:60s}") Duration ttl) {
        this.repository = repository;
        this.icons = icons;
        this.shown = new CachedSetting<>(settings, SHOW_KEY, value -> Optional.of(Boolean.parseBoolean(value.trim())),
                true, ttl);
        this.ttl = ttl;
    }

    @Override
    public String settingGroup() {
        return SettingGroups.MEMBER;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.bool(SHOW_KEY, true, "닉네임 옆에 회원 레벨(이름·아이콘)을 보여 줌"));
    }

    /** Every level in use, lowest first. */
    public List<Level> all() {
        var now = Instant.now();
        var current = cached;
        if (current != null && now.isBefore(current.until())) {
            return current.levels();
        }
        var levels = repository.findAllByOrderByLevelNoAsc().stream().map(this::view).toList();
        if (!ttl.isZero()) {
            cached = new Cached(levels, now.plus(ttl));
        }
        return levels;
    }

    /** The highest level in use. */
    public int highest() {
        var levels = all();
        return levels.isEmpty() ? DEFAULT_HIGHEST : levels.getLast().level();
    }

    /** The level with this number, or the nearest one in use (a stored level above the highest shows as the highest). */
    public Level of(int level) {
        var levels = all();
        if (levels.isEmpty()) {
            return new Level(level, defaultName(level), null);
        }
        int index = Math.clamp(level, VISITOR, levels.size()) - 1;
        return levels.get(index);
    }

    /** The mark shown next to a nickname: the level while the setting is on, else {@code null} (also for none). */
    public Level mark(Integer level) {
        return level == null || !shown.get() ? null : of(level);
    }

    /** Whether {@code level} is one in use (1 to the highest). */
    public boolean inUse(int level) {
        return level >= VISITOR && level <= highest();
    }

    /** The name a level starts with: "비회원" for level 1, "레벨 n" for the others. */
    public static String defaultName(int level) {
        return level == VISITOR ? "비회원" : "레벨 " + level;
    }

    private Level view(MemberLevel level) {
        return new Level(level.getLevelNo(), level.getName(), icons.urlOf(level.getIconFile()));
    }

    @TransactionalEventListener
    public void onChanged(MemberLevelsChangedEvent event) {
        cached = null;
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (SHOW_KEY.equals(event.key())) {
            shown.evict();
        }
    }
}
