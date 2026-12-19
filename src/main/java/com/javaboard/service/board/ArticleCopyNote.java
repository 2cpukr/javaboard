package com.javaboard.service.board;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleComment;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.member.User;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * The comment left on a copied or moved post by the board manager who did it, saying where it came from, while the
 * site setting {@code board.copy_move_comment} (group "게시판", default on) is on.
 */
@Component
public class ArticleCopyNote implements SiteSettingDefinitions {

    public static final String KEY = "board.copy_move_comment";

    private final ArticleCommentRepository comments;
    private final CachedSetting<Boolean> enabled;

    public ArticleCopyNote(ArticleCommentRepository comments, SiteSettingRepository repository,
                           @Value("${javaboard.board.settings-cache-ttl:60s}") Duration cacheTtl) {
        this.comments = comments;
        this.enabled = new CachedSetting<>(repository, KEY, value -> Optional.of(Boolean.parseBoolean(value.trim())),
                true, cacheTtl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.BOARD;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.bool(KEY, true, "게시글을 복사·이동하면 옮긴 관리자 이름으로 댓글을 남김"));
    }

    /** Leaves the comment on {@code copy} when the setting is on. */
    void leave(Article copy, Board from, User manager, boolean move) {
        if (enabled.get()) {
            comments.save(ArticleComment.on(copy, manager,
                    "이 게시물은 " + from.getName() + " 게시판에서 " + (move ? "이동" : "복사") + "되었습니다."));
        }
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (KEY.equals(event.key())) {
            enabled.evict();
        }
    }
}
