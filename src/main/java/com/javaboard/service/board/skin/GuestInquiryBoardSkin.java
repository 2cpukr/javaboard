package com.javaboard.service.board.skin;

import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardSettings;
import com.javaboard.domain.board.ExtraColumn;
import com.javaboard.domain.board.ListScope;
import com.javaboard.domain.board.SecretMode;
import com.javaboard.dto.board.ArticleListView;
import com.javaboard.dto.board.ArticleRow;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.board.RowBadge;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.board.comment.CommentQueryService;
import com.javaboard.service.member.MemberMask;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 상담 문의: visitors (with the board's WRITE for level 1) and members ask through the board's own form
 * ({@value #FORM}, controller/board/GuestInquiryController): title, name, contact, text and the consent to collecting
 * them. Only board managers see the questions (always secret, each member's own listed to them, a visitor never sees
 * theirs again); the 1:1 문의 list. Managers see name and contact hidden in part until they ask
 * (service/board/inquiry/InquiryPersonalInfo). Name and contact are the post's {@link #NAME} and {@link #CONTACT} columns, the
 * consent record {@link #CONSENT}; inquiries older than the board's retention are deleted (service/board/inquiry).
 */
@Component
@Order(60)
public class GuestInquiryBoardSkin implements BoardSkin {

    public static final String ID = "guest_inquiry";
    public static final String FORM = "contact";
    public static final ExtraColumn NAME = ExtraColumn.TEXT_1;
    public static final ExtraColumn CONTACT = ExtraColumn.TEXT_2;
    public static final ExtraColumn CONSENT = ExtraColumn.TEXT_3;
    /** How the consent record starts; it tells an inquiry from a post the board had under another skin. */
    public static final String CONSENT_PREFIX = "agreed=";
    public static final String RETENTION_DAYS = "retentionDays";

    private static final List<SkinField> FIELDS = List.of(
            SkinField.text("name", "이름", NAME).maxLength(30).mandatory().personal(MemberMask::nickname),
            SkinField.text("contact", "연락처", CONTACT).maxLength(100).mandatory()
                    .matching("(0\\d{1,2}-?\\d{3,4}-?\\d{4})|([^\\s@]+@[^\\s@]+\\.[^\\s@]+)",
                            "010-1234-5678 또는 name@example.com").personal(MemberMask::contact));

    private final CommentQueryService comments;

    public GuestInquiryBoardSkin(CommentQueryService comments) {
        this.comments = comments;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String label() {
        return "상담 문의";
    }

    @Override
    public String listFragment() {
        return "board/skins/inquiry :: list";
    }

    @Override
    public Map<String, Object> listExtras(Board board, ArticleListView list, BoardPermissions permissions) {
        return Map.of("answered", answered(board, list));
    }

    @Override
    public Map<Long, RowBadge> columnBadges(Board board, ArticleListView list) {
        return RowBadge.answers(list, answered(board, list));
    }

    /** The list itself: it marks the questions without an answer. */
    @Override
    public String waitingPath(String base) {
        return base;
    }

    private Set<Long> answered(Board board, ArticleListView list) {
        return comments.answered(board.getId(), list.rows().stream().map(ArticleRow::id).toList());
    }

    @Override
    public List<SkinField> fields() {
        return FIELDS;
    }

    @Override
    public List<SkinOption> options() {
        return List.of(SkinOption.number(RETENTION_DAYS, "보관 일수", 30, 3650, 365));
    }

    @Override
    public String writeForm() {
        return FORM;
    }

    /** Questions hold names and contacts: listed only to their own member, readable only by them and managers. */
    @Override
    public void requireSettings(BoardSettings settings) {
        if (settings.listScope() != ListScope.OWN || settings.secretMode() != SecretMode.ALWAYS) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "skin",
                    "상담 문의 스킨은 목록 범위 '본인 글만', 비밀글 '항상 비밀글'로만 쓸 수 있습니다.");
        }
    }

    @Override
    public String guestName(ArticleHead article) {
        return article.getExtras().get(NAME) instanceof String name ? visitor(MemberMask.nickname(name)) : null;
    }

    /** A visitor's name as the post's author. */
    public static String visitor(String name) {
        return name + " (비회원)";
    }

    @Override
    public String suggestedSettings() {
        return "secretMode=ALWAYS listScope=OWN contentEditor=TEXT useAttachment=false usePoll=false "
                + "useRecommend=false useDisrecommend=false showVotesInList=false useReport=false useScrap=false "
                + "popularEnabled=false";
    }
}
