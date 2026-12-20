package com.javaboard.service.board;

import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.PostText;
import com.javaboard.service.wordfilter.WordFilterList;
import com.javaboard.service.wordfilter.WordScanItem;
import com.javaboard.service.wordfilter.WordScanPages;
import com.javaboard.service.wordfilter.WordScanSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.Limit;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Predicate;

/**
 * Posts (title and text) and comments that are not deleted, newest {@value #RECENT} of each, for the administrator's
 * banned-word search ({@link WordScanSource}; the content list).
 */
@Configuration(proxyBeanMethods = false)
public class PostWordScans {

    /** How many of the newest posts, and of the newest comments, are searched. */
    public static final int RECENT = 20_000;

    @Bean
    WordScanSource articleWordScan(ArticleRepository articles) {
        return new PostWordScan("article", "글", 10, (before, size) -> articles.findTextsBefore(before, limit(size)), "");
    }

    @Bean
    WordScanSource commentWordScan(ArticleCommentRepository comments) {
        return new PostWordScan("comment", "댓글", 20, (before, size) -> comments.findTextsBefore(before, limit(size)),
                "#comment-");
    }

    private static Limit limit(int size) {
        return Limit.of(size);
    }

    /** Posts or comments; {@code anchor} is followed by the row's id in the link (comments) or empty (posts). */
    private record PostWordScan(String kind, String label, int order, BiFunction<Long, Integer, List<PostText>> page,
                                String anchor) implements WordScanSource {

        @Override
        public WordFilterList list() {
            return WordFilterList.CONTENT;
        }

        @Override
        public int scan(Predicate<WordScanItem> visitor) {
            return WordScanPages.scan(RECENT, page, PostText::id, row -> new WordScanItem(row.text(), row.title(),
                    row.boardName(), "/boards/" + row.boardCode() + "/" + row.articleId()
                    + (anchor.isEmpty() ? "" : anchor + row.id()), row.createdAt()), visitor);
        }
    }
}
