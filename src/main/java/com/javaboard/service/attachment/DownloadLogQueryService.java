package com.javaboard.service.attachment;

import com.javaboard.domain.attachment.AttachmentDownload;
import com.javaboard.dto.attachment.DownloadLogView;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.repository.attachment.AttachmentDownloadRepository;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.BoardEntry;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.member.MemberMask;
import com.javaboard.service.partition.LogRetention;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The download history for administrators (menu {@value #MENU}), newest first, of all boards or one; a page costs a
 * fixed number of queries (boards, live posts, names), never one per row.
 */
@Service
public class DownloadLogQueryService {

    public static final String MENU = "attachment-downloads";
    private static final String DELETED_BOARD = "(삭제된 게시판)";
    private static final String VISITOR = "비회원";

    private final AttachmentDownloadRepository downloads;
    private final ArticleRepository articles;
    private final BoardDirectory boards;
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;
    private final AdminListSettings listSettings;
    private final LogRetention retention;

    public DownloadLogQueryService(AttachmentDownloadRepository downloads, ArticleRepository articles,
                                   BoardDirectory boards, MemberDisplayNames names, DisplayTime displayTime,
                                   AdminListSettings listSettings, LogRetention retention) {
        this.downloads = downloads;
        this.articles = articles;
        this.boards = boards;
        this.names = names;
        this.displayTime = displayTime;
        this.listSettings = listSettings;
        this.retention = retention;
    }

    @Transactional(readOnly = true)
    public List<BoardEntry> boards() {
        return boards.all();
    }

    @Transactional(readOnly = true)
    public int retentionMonths() {
        return retention.months(LogRetention.DOWNLOAD_KEY);
    }

    /** One page (1-based), of one board or all ({@code boardId} null). */
    @Transactional(readOnly = true)
    public Page<DownloadLogView> page(Long boardId, int page) {
        var request = PageRequest.of(PageNavigation.index(page), listSettings.pageSize());
        var rows = boardId == null ? downloads.findAllByOrderByCreatedAtDescIdDesc(request)
                : downloads.findByBoardIdOrderByCreatedAtDescIdDesc(boardId, request);
        var list = rows.getContent();
        Map<Long, BoardEntry> boardsById = boards().stream()
                .collect(Collectors.toMap(BoardEntry::id, Function.identity()));
        Set<Long> liveArticles = new HashSet<>();
        liveArticles.addAll(articles.findExistingIds(list.stream().map(AttachmentDownload::getArticleId)
                .collect(Collectors.toSet())));
        var people = names.of(list.stream().map(AttachmentDownload::getUserId).filter(Objects::nonNull).toList());
        return rows.map(row -> {
            var board = boardsById.get(row.getBoardId());
            return new DownloadLogView(row.getId(), displayTime.format(row.getCreatedAt()),
                    board == null ? DELETED_BOARD : board.name(), row.getFileName(), row.getAccessType().label(),
                    board != null && liveArticles.contains(row.getArticleId())
                            ? "/boards/" + board.code() + "/" + row.getArticleId() : null,
                    row.getUserId() == null ? VISITOR : MemberDisplayNames.maskedNameOf(people, row.getUserId()),
                    row.getUserId() != null && MemberDisplayNames.knownNameOf(people, row.getUserId()) != null,
                    MemberMask.ip(row.getIpAddress()), row.getUserAgent());
        });
    }

    /** Who made download {@code id} and from where, whole; empty when there is no such row. */
    @Transactional(readOnly = true)
    public Optional<LogPersonal> personal(long id) {
        return downloads.findById(id).map(row -> LogPersonal.named(row.getUserId(), names.known(row.getUserId()),
                row.getIpAddress()));
    }
}
