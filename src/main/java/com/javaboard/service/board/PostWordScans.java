package com.javaboard.service.board;

import com.javaboard.dto.board.PostLinks;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.PostText;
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
 * Post titles, post texts, the skins' extra text fields and all comments that are not deleted, for the administrator's
 * word search ({@link WordScanSource}). Other modules with text that belongs to a post (polls, attachments) make their
 * sources with {@link #source}.
 */
@Configuration(proxyBeanMethods = false)
public class PostWordScans {

    @Bean
    WordScanSource articleTitleWordScan(ArticleRepository articles) {
        return source("article-title", "글 제목", 10, "", (before, size) -> articles.findTitlesBefore(before, limit(size)));
    }

    @Bean
    WordScanSource articleContentWordScan(ArticleRepository articles) {
        return source("article-content", "글 내용", 15, "", (before, size) -> articles.findTextsBefore(before, limit(size)));
    }

    @Bean
    WordScanSource articleExtrasWordScan(ArticleRepository articles) {
        return source("article-extras", "글 추가 칸", 16, "", (before, size) -> articles.findExtrasBefore(before, limit(size)));
    }

    @Bean
    WordScanSource commentWordScan(ArticleCommentRepository comments) {
        return source("comment", "댓글", 20, PostLinks.COMMENT, (before, size) -> comments.findTextsBefore(before, limit(size)));
    }

    /**
     * A source of texts that belong to a post, read page by page from each of {@code pages} in turn (rows below an id,
     * newest first). A hit opens the post; with a {@code rowLink} (e.g. {@link PostLinks#COMMENT}) followed by the row's id.
     */
    @SafeVarargs
    public static WordScanSource source(String kind, String label, int order, String rowLink,
                                        BiFunction<Long, Integer, List<PostText>>... pages) {
        return new PostWordScan(kind, label, order, rowLink, List.of(pages));
    }

    private static Limit limit(int size) {
        return Limit.of(size);
    }

    private record PostWordScan(String kind, String label, int order, String rowLink,
                                List<BiFunction<Long, Integer, List<PostText>>> pages) implements WordScanSource {

        @Override
        public int scan(Predicate<WordScanItem> visitor) {
            var stopped = new boolean[1];
            Predicate<WordScanItem> watched = item -> {
                var more = visitor.test(item);
                stopped[0] = !more;
                return more;
            };
            var count = 0;
            for (var page : pages) {
                if (stopped[0]) {
                    break;
                }
                count += WordScanPages.scan(page, PostText::id, row -> new WordScanItem(row.text(), row.title(),
                        row.boardName(), "/boards/" + row.boardCode() + "/" + row.articleId()
                        + (rowLink.isEmpty() ? "" : rowLink + row.id()), row.createdAt(),
                        row.closed() ? row.boardId() : null), watched);
            }
            return count;
        }
    }
}
