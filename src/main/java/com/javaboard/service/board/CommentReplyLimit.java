package com.javaboard.service.board;

import com.javaboard.domain.board.ArticleComment;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * How many replies one comment may have, site-wide (site setting {@value #KEY}, not per board: user decision
 * 2026-12-20). A comment's replies all show on its comment page, so a full one keeps that page short: the reply
 * button goes and readers are asked to write a new comment instead. Replies not deleted are counted.
 */
@Component
public class CommentReplyLimit implements SiteSettingDefinitions {

    public static final String KEY = "comment.max_replies";
    static final int DEFAULT = 30;
    static final int MIN = 1;
    static final int MAX = 1000;

    private final ArticleCommentRepository comments;
    private final CachedSetting<Integer> setting;

    public CommentReplyLimit(ArticleCommentRepository comments, SiteSettingRepository settings,
                             @Value("${javaboard.board.settings-cache-ttl:60s}") Duration settingsCacheTtl) {
        this.comments = comments;
        this.setting = new CachedSetting<>(settings, KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, MIN, MAX, DEFAULT)), DEFAULT,
                settingsCacheTtl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.BOARD;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(KEY, DEFAULT, MIN, MAX,
                "댓글 하나에 달 수 있는 답글 수 (모든 게시판 공통, 다 차면 새 댓글로 쓰도록 안내, 1~1000)",
                "댓글 하나의 답글 수는 1~1000 사이의 정수로 입력하세요."));
    }

    public int get() {
        return setting.get();
    }

    /** Refuses a reply under {@code to}'s comment (its own, or its parent's for a reply) once that one is full. */
    public void requireRoom(Long boardId, ArticleComment to) {
        var root = to.getParentId() == null ? to.getId() : to.getParentId();
        if (comments.countLiveReplies(boardId, root) >= get()) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "이 댓글에는 답글이 가득 찼습니다(최대 " + get() + "개). 새 댓글로 써 주세요.");
        }
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (KEY.equals(event.key())) {
            setting.evict();
        }
    }
}
