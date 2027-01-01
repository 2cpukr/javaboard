package com.javaboard.service.board;

import com.javaboard.service.board.skin.BoardSkinChoices;
import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.dto.board.BoardAdminView;
import com.javaboard.dto.board.BoardCopyRequest;
import com.javaboard.dto.board.BoardRequest;
import com.javaboard.dto.board.CategoryView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.BoardGroupRepository;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.service.acl.AclRuleService;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.board.home.HomeLayout;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Boards ({@code boards}), on the admin menu {@value #MENU}. The code (the board's address) is fixed once created; a
 * board can move to another group. A new board has no permissions of its own and follows its group's, unless it takes
 * another board's ({@link BoardCopyRequest}, with what other modules keep of a board: {@link BoardCopyEvent}). A board with
 * posts cannot be deleted (it can be switched off); deleting one drops its permissions. Every change is audited in the same
 * transaction; a change publishes {@link BoardUpdatedEvent} (e.g. popular posts register the posts that meet new criteria).
 */
@Service
public class BoardAdminService {

    public static final String MENU = "boards";

    private final ApplicationEventPublisher events;
    private final BoardRepository boards;
    private final BoardGroupRepository groups;
    private final ArticleRepository articles;
    private final AclRuleService aclRules;
    private final AuditRecorder auditRecorder;
    private final DisplayTime displayTime;
    private final BoardSkinChoices skins;
    private final BoardCategoryAdmin categories;

    public BoardAdminService(BoardRepository boards, BoardGroupRepository groups, ArticleRepository articles,
                             AclRuleService aclRules, AuditRecorder auditRecorder, DisplayTime displayTime,
                             ApplicationEventPublisher events, BoardSkinChoices skins, BoardCategoryAdmin categories) {
        this.categories = categories;
        this.skins = skins;
        this.events = events;
        this.boards = boards;
        this.groups = groups;
        this.articles = articles;
        this.aclRules = aclRules;
        this.auditRecorder = auditRecorder;
        this.displayTime = displayTime;
    }

    /** Every board, by group and then the board's order; whether each has permissions of its own in one query. */
    @Transactional(readOnly = true)
    public List<BoardAdminView> findAll() {
        var all = boards.findAllInOrder();
        var own = aclRules.keysWithOwnRules(BoardAcl.BOARD,
                all.stream().map(board -> String.valueOf(board.getId())).toList());
        var byBoard = categories.ofBoards(all.stream().map(Board::getId).toList());
        return all.stream().map(board -> toView(board, own, byBoard)).toList();
    }

    /** The boards that cannot be deleted because they have posts. */
    @Transactional(readOnly = true)
    public Set<Long> withPosts() {
        return boards.findIdsWithPosts();
    }

    @Transactional
    public BoardAdminView create(BoardRequest request) {
        if (request.code() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "code", "영문 주소를 입력하세요.");
        }
        if (HomeLayout.WORDS.contains(request.code())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "code", "첫 화면 배치에서 쓰는 말이라 영문 주소로 쓸 수 없습니다("
                    + String.join(", ", HomeLayout.WORDS) + ").");
        }
        if (boards.existsByCode(request.code())) {
            throw new BusinessException(HttpStatus.CONFLICT, "code", "다른 게시판이 쓰는 영문 주소입니다.");
        }
        skins.require(request.settings());
        var group = group(request);
        var board = new Board(group, request.code(), request.settings());
        board.place(boards.nextSortOrder(group.getId()));
        changeOptions(board, request);
        board = boards.save(board);
        categories.save(board, request.categoryMode(), request.categories());
        events.publishEvent(new BoardCreatedEvent(board.getId()));
        auditRecorder.recordAdminAction(AuditAction.BOARD_CREATE, String.valueOf(board.getId()));
        copy(board.getId(), request.copy());
        return toView(board);
    }

    @Transactional
    public BoardAdminView update(Long id, BoardRequest request) {
        var board = find(id);
        skins.require(request.settings());
        var group = group(request);
        boolean joins = !group.getId().equals(board.getGroup().getId());
        board.change(group, request.settings());
        if (joins) {
            board.place(boards.nextSortOrder(group.getId()));
        }
        changeOptions(board, request);
        categories.save(board, request.categoryMode(), request.categories());
        events.publishEvent(new BoardUpdatedEvent(id));
        auditRecorder.recordAdminAction(AuditAction.BOARD_UPDATE, String.valueOf(id));
        copy(id, request.copy());
        return toView(board);
    }

    /** The choices kept on the board itself rather than in its {@code BoardSettings}; a new one goes here, for both. */
    private static void changeOptions(Board board, BoardRequest request) {
        board.changeShowGlobalNotices(request.showGlobalNotices());
        board.changeGiveaways(request.useGiveaway());
        board.changeListUnderPost(request.listUnderPost());
        board.changePhotoFilter(request.photoFilter());
        board.changeFindAds(request.findAds());
        board.changeCommentMedia(request.commentPhotos(), request.commentVideos());
        board.changeSecretCommentsShared(request.secretCommentsShared());
        board.changeSecretPostsShared(request.secretPostsShared());
        board.changeCommentLocks(request.editLockComments(), request.deleteLockComments());
        board.changeAuthorClosesComments(request.authorClosesComments(), request.closeCommentsFrom());
        board.changeCollection(request.useCollection());
    }

    /** What the board takes from another one: its permissions here, the rest by the modules that keep it. */
    private void copy(Long id, BoardCopyRequest copy) {
        if (copy == null) {
            return;
        }
        if (!boards.existsById(copy.from())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "copy", "설정을 가져올 게시판을 찾을 수 없습니다.");
        }
        if (copy.acl()) {
            aclRules.copy(BoardAcl.board(copy.from()), BoardAcl.board(id));
        }
        events.publishEvent(new BoardCopyEvent(id, copy));
    }

    @Transactional
    public void delete(Long id) {
        var board = find(id);
        if (articles.existsByBoard_Id(id)) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "글이 있는 게시판은 삭제할 수 없습니다. 게시판을 닫으면 화면에서 숨길 수 있습니다.");
        }
        aclRules.forget(BoardAcl.board(id));
        events.publishEvent(new BoardDeletingEvent(id));
        boards.delete(board);
        auditRecorder.recordAdminAction(AuditAction.BOARD_DELETE, String.valueOf(id));
    }

    /** 404 unless the board exists (for other modules' settings of a board). */
    @Transactional(readOnly = true)
    public void requireExists(Long id) {
        find(id);
    }

    private Board find(Long id) {
        return boards.findById(id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "게시판을 찾을 수 없습니다."));
    }

    private BoardGroup group(BoardRequest request) {
        return groups.findById(request.groupId())
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "groupId", "게시판 그룹을 찾을 수 없습니다."));
    }

    private BoardAdminView toView(Board board) {
        return toView(board, aclRules.keysWithOwnRules(BoardAcl.BOARD, List.of(String.valueOf(board.getId()))),
                categories.ofBoards(List.of(board.getId())));
    }

    private BoardAdminView toView(Board board, Set<String> withOwnRules, Map<Long, List<CategoryView>> byBoard) {
        var group = board.getGroup();
        return new BoardAdminView(board.getId(), group.getId(), group.getName(), board.getCode(), board.getName(),
                board.getDescription(), board.getPageRows(), board.getDeletedCommentDisplay(), board.getSortOrder(),
                board.isActive(), board.getVoting().recommend(), board.getVoting().disrecommend(),
                board.getVoting().showInList(), board.isReportable(), board.allowsPolls(), board.allowsScraps(), board.getSecretMode(), board.getListScope(), board.getAttachments(), board.getEditor(), board.getNewMark(),
                board.getSkin(), board.getLatestSkin(), board.getPopular(), withOwnRules.contains(String.valueOf(board.getId())),
                displayTime.format(board.getCreatedAt()), board.showsGlobalNotices(),
                board.allowsGiveaways(), board.listsUnderPost(), board.offersPhotoFilter(), board.findsAds(), board.allowsCommentPhotos(), board.allowsCommentVideos(), board.sharesSecretComments(), board.sharesSecretPosts(), board.getEditLockComments(), board.getDeleteLockComments(), board.letsAuthorsCloseComments(), board.getCloseCommentsFrom(), board.allowsCollection(),
                board.getCategoryMode(), byBoard.getOrDefault(board.getId(), List.of()));
    }
}
