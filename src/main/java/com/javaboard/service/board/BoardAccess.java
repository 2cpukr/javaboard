package com.javaboard.service.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ListScope;
import com.javaboard.domain.board.NoticeScope;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.BoardEntry;
import com.javaboard.security.AccountKind;
import com.javaboard.security.RequestMemo;
import com.javaboard.service.acl.MemberAclService;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.member.level.MemberLevels;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Which boards a visitor sees and what they may do there. Only active boards of active groups are open; what each
 * visitor may do comes from the member ACL ({@code BOARD}, following {@code BOARD_GROUP}). A top administrator may do
 * everything on every open board (read, write, reply, comment, download and manage), whatever its rules; any other
 * administrator what the rules give their member account, so they read secret posts and delete others' only on the
 * boards they manage (as {@link ManagedBoards}). A single post may also be opened to who handles it ({@link PostHandler}).
 */
@Service
public class BoardAccess {

    static final String UNKNOWN = "게시판을 찾을 수 없습니다.";
    static final String CLOSED = "잠시 닫은 게시판입니다. 나중에 다시 와 주세요.";

    private final BoardDirectory directory;
    private final MemberAclService acl;
    private final List<PostHandler> handlers;
    private final BoardSkins skins;

    public BoardAccess(BoardDirectory directory, MemberAclService acl, List<PostHandler> handlers, BoardSkins skins) {
        this.skins = skins;
        this.handlers = handlers;
        this.directory = directory;
        this.acl = acl;
    }

    /**
     * The open board with this code; 404 for an unknown or closed one. Who could see a closed board's list is told that
     * it is closed for now; for anyone else it reads as one that does not exist. Kept in memory until a board changes
     * ({@link BoardDirectory#withSettings}), so it is for reading only.
     */
    public Board open(String code) {
        var found = directory.withSettings(code);
        return found.filter(board -> board.isActive() && board.getGroup().isActive()).orElseThrow(() ->
                new BusinessException(HttpStatus.NOT_FOUND, found.isPresent() && permissions(
                        SecurityContextHolder.getContext().getAuthentication(), found.get()).list() ? CLOSED : UNKNOWN));
    }

    /** The open board, when the visitor may read its posts (403 otherwise): pages and the app API alike. */
    @Transactional(readOnly = true)
    public Board openReadable(String code, Authentication authentication) {
        var board = open(code);
        require(permissions(authentication, board).read(), "이 게시판의 글을 볼 권한이 없습니다.");
        return board;
    }

    /** The open board, when the visitor may write a post or a reply on it: what goes with one (its poll, its giveaway). */
    @Transactional(readOnly = true)
    public Board openWritable(String code, Authentication authentication) {
        var board = open(code);
        var permissions = permissions(authentication, board);
        require(permissions.write() || permissions.reply(), "이 게시판에 글을 쓸 권한이 없습니다.");
        return board;
    }

    /** The board, when the visitor may write a new post on it (403 otherwise; a reply alone is not enough). */
    @Transactional(readOnly = true)
    public Board requireWrite(Board board, Authentication authentication) {
        require(permissions(authentication, board).write(), "이 게시판에 글을 쓸 권한이 없습니다.");
        return board;
    }

    /** Every permission on the board in one ACL lookup; no replies where its skin has no reply posts, whatever its rules. */
    @Transactional(readOnly = true)
    public BoardPermissions permissions(Authentication authentication, Board board) {
        var granted = granted(authentication, board);
        return skins.of(board.getSkin()).replyPosts() ? granted : granted.withoutReplies();
    }

    private BoardPermissions granted(Authentication authentication, Board board) {
        var key = String.valueOf(board.getId());
        if (AccountKind.ADMINISTRATOR.matches(authentication)) {
            return BoardPermissions.of(topAdministrator(authentication) ? EnumSet.allOf(AclPermission.class)
                    : acl.permissionsOfMember(accountId(authentication), BoardAcl.BOARD, key));
        }
        return BoardPermissions.of(acl.permissionsOn(authentication, BoardAcl.BOARD, key));
    }

    /**
     * The permissions for one post's page, files and moderation: the board's, and whoever handles the post
     * ({@link PostHandler}) reads it and may make it secret.
     */
    @Transactional(readOnly = true)
    public BoardPermissions permissions(Authentication authentication, Board board, Long articleId) {
        var permissions = permissions(authentication, board);
        return !permissions.manage() && AccountKind.ADMINISTRATOR.matches(authentication) && handlers.stream()
                .anyMatch(handler -> handler.handles(authentication, board.getId(), articleId))
                ? permissions.handling() : permissions;
    }

    private static Long accountId(Authentication authentication) {
        return ((DatabaseUserPrincipal) authentication.getPrincipal()).getUserId();
    }

    /**
     * The notice scopes the visitor may give the board's posts: a group notice for a top administrator and for the
     * managers (MANAGE, by the member ACL) of the board's group, a site-wide notice for administrator accounts (reaching
     * every board for a top administrator, the boards they manage for others: {@link ManagedBoards}).
     */
    @Transactional(readOnly = true)
    public Set<NoticeScope> noticeScopes(Authentication authentication, Board board) {
        var scopes = EnumSet.noneOf(NoticeScope.class);
        if (authentication == null || !(authentication.getPrincipal() instanceof DatabaseUserPrincipal principal)) {
            return scopes;
        }
        boolean administrator = AccountKind.ADMINISTRATOR.matches(authentication);
        if ((administrator && topAdministrator(authentication)) || acl.permissionsOfMember(principal.getUserId(),
                BoardAcl.GROUP, String.valueOf(board.getGroup().getId())).contains(AclPermission.MANAGE)) {
            scopes.add(NoticeScope.GROUP);
        }
        if (administrator) {
            scopes.add(NoticeScope.SITE);
        }
        return scopes;
    }

    /** Signed in as a top administrator ({@code SUPER_ADMIN}). */
    public static boolean topAdministrator(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> AdminRole.SUPER_ADMIN.authority().equals(authority.getAuthority()));
    }

    /** Refuses (403) what the visitor may not do, with the reason shown on the page. */
    public static void require(boolean allowed, String message) {
        if (!allowed) {
            throw new BusinessException(HttpStatus.FORBIDDEN, message);
        }
    }

    /**
     * The open boards whose list the visitor may see (LIST), by group in display order; one ACL lookup for all of them, worked out once
     * per request (the sidebar and the page both use it).
     */
    @Transactional(readOnly = true)
    public List<BoardMenu> menu(Authentication authentication) {
        var who = authentication == null ? "-" : authentication.getName();
        return RequestMemo.get(BoardAccess.class.getName() + ".menu." + who,
                () -> menu(authentication, AclPermission.LIST));
    }

    /** The open boards whose posts the visitor may read (READ), by group in display order (site search). */
    @Transactional(readOnly = true)
    public List<BoardMenu> readable(Authentication authentication) {
        return menu(authentication, AclPermission.READ);
    }

    /** Whether every member may write on the board by the rules about levels, new ones too, whoever asks. */
    @Transactional(readOnly = true)
    public boolean membersWrite(Board board) {
        return acl.lowestLevel(BoardAcl.BOARD, String.valueOf(board.getId()), AclPermission.WRITE,
                MemberLevels.NEW_MEMBER).isPresent();
    }

    /** Whether every member may read every post of the board, as {@link #membersWrite}: not one for chosen levels or groups, nor of one's own posts only. */
    @Transactional(readOnly = true)
    public boolean membersRead(Board board) {
        var key = String.valueOf(board.getId());
        return board.getListScope() == ListScope.ALL
                && acl.allowedKeysOfLevel(MemberLevels.NEW_MEMBER, BoardAcl.BOARD, List.of(key), AclPermission.READ).contains(key);
    }

    /** The open boards with {@link #membersRead} whose list every member may see too, by id. */
    @Transactional(readOnly = true)
    public Set<Long> openToMembers() {
        var boards = openBoards().stream().filter(board -> board.listScope() == ListScope.ALL).toList();
        var keys = boards.stream().map(board -> String.valueOf(board.id())).toList();
        var listed = acl.allowedKeysOfLevel(MemberLevels.NEW_MEMBER, BoardAcl.BOARD, keys, AclPermission.LIST);
        var read = acl.allowedKeysOfLevel(MemberLevels.NEW_MEMBER, BoardAcl.BOARD, keys, AclPermission.READ);
        return boards.stream().map(BoardEntry::id).filter(id -> listed.contains(String.valueOf(id)) && read.contains(String.valueOf(id)))
                .collect(Collectors.toSet());
    }

    /** The open boards where the visitor has {@code permission}, by id. */
    @Transactional(readOnly = true)
    public Set<Long> with(Authentication authentication, AclPermission permission) {
        return menu(authentication, permission).stream().flatMap(group -> group.boards().stream())
                .map(BoardMenu.Item::id).collect(Collectors.toSet());
    }

    /** The open boards the visitor manages, by group in display order. */
    @Transactional(readOnly = true)
    public List<BoardMenu> managed(Authentication authentication) {
        return menu(authentication, AclPermission.MANAGE);
    }

    /** {@link #managed} without {@code board}: where its manager may copy or move a post; empty when there is no other. */
    @Transactional(readOnly = true)
    public List<BoardMenu> managedBeside(Authentication authentication, Board board) {
        return managed(authentication).stream().map(group -> group.without(board.getId()))
                .filter(group -> !group.boards().isEmpty()).toList();
    }

    /** Every open board by group in display order, whoever may see it. */
    @Transactional(readOnly = true)
    public List<BoardMenu> open() {
        return byGroup(openBoards());
    }

    private List<BoardEntry> openBoards() {
        return directory.all().stream().filter(BoardEntry::open).toList();
    }

    private List<BoardMenu> menu(Authentication authentication, AclPermission permission) {
        var open = openBoards();
        if (open.isEmpty()) {
            return List.of();
        }
        var keys = open.stream().map(board -> String.valueOf(board.id())).toList();
        var allowed = !AccountKind.ADMINISTRATOR.matches(authentication)
                ? acl.allowedKeys(authentication, BoardAcl.BOARD, keys, permission)
                : topAdministrator(authentication) ? Set.copyOf(keys)
                : acl.allowedKeysOfMember(accountId(authentication), BoardAcl.BOARD, keys, permission);
        return byGroup(open.stream().filter(board -> allowed.contains(String.valueOf(board.id()))).toList());
    }

    private static List<BoardMenu> byGroup(List<BoardEntry> boards) {
        var groups = new LinkedHashMap<Long, BoardMenu>();
        for (var board : boards) {
            groups.computeIfAbsent(board.groupId(), id -> new BoardMenu(id, board.groupName(), new ArrayList<>()))
                    .boards().add(new BoardMenu.Item(board.id(), board.code(), board.name(),
                            board.listScope() == ListScope.ALL));
        }
        return List.copyOf(groups.values());
    }
}
