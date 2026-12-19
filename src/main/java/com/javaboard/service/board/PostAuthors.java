package com.javaboard.service.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.common.LinkedText;
import com.javaboard.service.board.skin.SkinFields;
import com.javaboard.service.member.MemberBioService;
import com.javaboard.service.member.MemberDisplayNames;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

/** The author of one post as its page shows them: name (or a guest's name), level, icon and signature. */
@Component
class PostAuthors {

    private final SkinFields skinFields;
    private final MemberDisplayNames names;
    private final MemberBioService bios;

    PostAuthors(SkinFields skinFields, MemberDisplayNames names, MemberBioService bios) {
        this.skinFields = skinFields;
        this.names = names;
        this.bios = bios;
    }

    MemberDisplayNames.Author of(Board board, Article article) {
        return ArticleQueryService.author(skinFields, board, article, names.authors(Collections.singleton(article.getAuthorId())));
    }

    /** The author's signature shown under the post, {@code null} when none. */
    List<LinkedText.Part> signature(MemberDisplayNames.Author author, Article article) {
        return bios.signatureUnder(author, article.getAuthorId());
    }
}
