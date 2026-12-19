package com.javaboard.service.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleComment;
import com.javaboard.service.member.MemberDataCleaner;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Posts and comments outlive a purged member and keep pointing at the empty former member, so they still show the
 * nickname (as a withdrawn member's, {@code MemberDisplayNames}); nothing to change.
 */
@Component
public class ArticleMemberCleaner implements MemberDataCleaner {

    @Override
    public List<Class<?>> entities() {
        return List.of(Article.class, ArticleComment.class);
    }

    @Override
    public void clean(Long userId) {
        // Kept as they are.
    }
}
