package com.javaboard.service.board;

import com.javaboard.dto.member.MyBoardActivity;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.member.MemberDisplayNames;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

/**
 * One member's posts or comments on the whole site, for the admin screens (회원 관리, 신고 관리): the same lists as the
 * member's own 내 글·내 댓글 ({@link MyBoardActivityService}), read as the administrator sees the boards. Any account
 * that wrote something can be looked at, administrators and withdrawn members included (a reported post may be theirs).
 */
@Service
public class AuthorActivityService {

    /** What the list shows: the member's posts or their comments. */
    public enum Kind {
        ARTICLES("글"), COMMENTS("댓글");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }

        public String param() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** {@code articles} or {@code comments}; anything else shows the posts. */
        public static Kind of(String value) {
            return "comments".equals(value) ? COMMENTS : ARTICLES;
        }
    }

    /** The member's name as other screens show it ("탈퇴한 회원" once withdrawn) and one page of the list. */
    public record AuthorActivity(Long userId, String name, Kind kind, MyBoardActivity activity) {
    }

    private final MyBoardActivityService activity;
    private final MemberDisplayNames names;
    private final UserRepository users;

    public AuthorActivityService(MyBoardActivityService activity, MemberDisplayNames names, UserRepository users) {
        this.activity = activity;
        this.names = names;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public AuthorActivity find(Authentication viewer, Long userId, Kind kind, Long board, int page) {
        if (userId == null || !users.existsById(userId)) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "회원을 찾을 수 없습니다.");
        }
        var list = kind == Kind.COMMENTS ? activity.comments(viewer, userId, board, page)
                : activity.articles(viewer, userId, board, page);
        return new AuthorActivity(userId, MemberDisplayNames.nameOf(names.of(List.of(userId)), userId), kind, list);
    }
}
