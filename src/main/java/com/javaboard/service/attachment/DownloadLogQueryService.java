package com.javaboard.service.attachment;

import com.javaboard.domain.attachment.AttachmentDownload;
import com.javaboard.dto.attachment.DownloadLogFilter;
import com.javaboard.dto.attachment.DownloadLogView;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.dto.common.SearchWords;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.attachment.AttachmentDownloadRepository;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.BoardEntry;
import com.javaboard.repository.common.TextMatch;
import com.javaboard.service.block.AddressSearch;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.member.OpenedPersonal;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.service.partition.LogRetention;
import com.javaboard.service.settings.AdminListSettings;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The download history for administrators (menu {@value #MENU}), newest first, all or as a {@link DownloadLogFilter}
 * asks; a page costs a fixed number of queries (boards, live posts, names), never one per row.
 */
@Service
public class DownloadLogQueryService {

    public static final String MENU = "attachment-downloads";
    private static final String DELETED_BOARD = "(삭제된 게시판)";
    private static final String VISITOR = "비회원";
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private final AttachmentDownloadRepository downloads;
    private final ArticleRepository articles;
    private final BoardDirectory boards;
    private final MemberDisplayNames names;
    private final MemberRecords members;
    private final DisplayTime displayTime;
    private final OpenedPersonal opened;
    private final AdminListSettings listSettings;
    private final LogRetention retention;

    public DownloadLogQueryService(AttachmentDownloadRepository downloads, ArticleRepository articles,
                                   BoardDirectory boards, MemberDisplayNames names, MemberRecords members,
                                   DisplayTime displayTime, OpenedPersonal opened, AdminListSettings listSettings, LogRetention retention) {
        this.downloads = downloads;
        this.articles = articles;
        this.boards = boards;
        this.names = names;
        this.members = members;
        this.displayTime = displayTime;
        this.opened = opened;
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

    /** One page (1-based) of the downloads the filter keeps. */
    @Transactional(readOnly = true)
    public Page<DownloadLogView> page(DownloadLogFilter filter, int page) {
        var request = PageRequest.of(PageNavigation.index(page), listSettings.pageSize(), NEWEST_FIRST);
        var rows = downloads.findAll(matching(filter), request);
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
                    opened.ip(row.getIpAddress()), row.getUserAgent());
        });
    }

    /** The address a filter narrows the rows to, as the rows show it; {@code null} for none. */
    @Transactional(readOnly = true)
    public String addressName(DownloadLogFilter filter) {
        return filter.same() == null ? null : opened.ip(recorded(filter.same()));
    }

    private String recorded(Long id) {
        return downloads.findById(id).map(AttachmentDownload::getIpAddress)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "기록을 찾을 수 없습니다."));
    }

    private Specification<AttachmentDownload> matching(DownloadLogFilter filter) {
        var conditions = new ArrayList<Specification<AttachmentDownload>>();
        if (filter.board() != null) {
            conditions.add((root, query, cb) -> cb.equal(root.get("boardId"), filter.board()));
        }
        if (filter.same() != null) {
            var address = recorded(filter.same());
            conditions.add((root, query, cb) -> cb.equal(root.get("ipAddress"), address));
        }
        if (!filter.value().isEmpty()) {
            conditions.add(switch (filter.field()) {
                case FILE -> TextMatch.everyWord(SearchWords.of(filter.value()), List.of(TextMatch.attribute("fileName")));
                case MEMBER -> takenBy(members.idsNamed(filter.value()));
                case ORIGIN -> Specification.allOf(SearchWords.of(filter.value()).words().stream()
                        .map(DownloadLogQueryService::from).toList());
            });
        }
        return Specification.allOf(conditions);
    }

    private static Specification<AttachmentDownload> takenBy(Set<Long> memberIds) {
        return (root, query, cb) -> memberIds.isEmpty() ? cb.disjunction() : root.get("userId").in(memberIds);
    }

    /** Downloads from the address, or from addresses that start with these numbers or a browser with this word. */
    private static Specification<AttachmentDownload> from(String word) {
        if (AddressSearch.isWhole(word)) {
            return (root, query, cb) -> cb.equal(root.get("ipAddress"), word);
        }
        var places = new ArrayList<TextMatch.Place<AttachmentDownload>>();
        places.add(TextMatch.attribute("userAgent"));
        AddressSearch.startPattern(word).ifPresent(start ->
                places.add((root, query, cb, pattern) -> cb.like(root.get("ipAddress"), start)));
        return TextMatch.everyWord(new SearchWords(List.of(word)), places);
    }

    /** Who made download {@code id} and from where, whole; empty when there is no such row. */
    @Transactional(readOnly = true)
    public Optional<LogPersonal> personal(long id) {
        return downloads.findById(id).map(row -> LogPersonal.named(row.getUserId(), names.known(row.getUserId()),
                row.getIpAddress()));
    }
}
