package com.javaboard.service.board.skin;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.SkinOptionsRequest;
import com.javaboard.dto.board.SkinOptionsView;
import com.javaboard.exception.BusinessException;
import com.javaboard.exception.InvalidFieldsException;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.board.BoardCopyEvent;
import com.javaboard.service.member.MemberGroupAdminService;
import com.javaboard.service.member.MemberGroupDeletedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;

/**
 * A board's skin settings ({@code boards.skin_options}) for administrators: the settings its skin declares
 * ({@link BoardSkin#options()}) with the board's values, and saving them (each declared setting within its limits,
 * audited {@code BOARD_SKIN_OPTIONS_UPDATE}). A member group a board names in them is not deleted.
 */
@Service
public class SkinOptionsService {

    private final BoardRepository boards;
    private final BoardSkins skins;
    private final AuditRecorder auditRecorder;
    private final MemberGroupAdminService groups;

    public SkinOptionsService(BoardRepository boards, BoardSkins skins, AuditRecorder auditRecorder,
                              MemberGroupAdminService groups) {
        this.groups = groups;
        this.boards = boards;
        this.skins = skins;
        this.auditRecorder = auditRecorder;
    }

    @Transactional(readOnly = true)
    public SkinOptionsView find(Long boardId) {
        return view(board(boardId));
    }

    @Transactional
    public SkinOptionsView save(Long boardId, SkinOptionsRequest request) {
        var board = board(boardId);
        var skin = skins.of(board.getSkin());
        var options = requireOptions(skin);
        var values = new LinkedHashMap<String, Long>();
        var refusals = new LinkedHashMap<String, List<String>>();
        for (var option : options) {
            var value = request.values().get(option.name());
            if (option.isGroup() && (value == null || choices(option).stream().noneMatch(choice -> choice.value() == value))) {
                refusals.put(option.name(), List.of(option.label() + "을(를) 고르세요."));
            } else if (value == null || !option.allows(value)) {
                refusals.put(option.name(), List.of(option.label() + "은(는) "
                        + String.format("%,d", option.min()) + " 이상 " + String.format("%,d", option.max())
                        + " 이하로 입력하세요."));
            }
            values.put(option.name(), value);
        }
        if (!refusals.isEmpty()) {
            throw new InvalidFieldsException(refusals);
        }
        if (!options.stream().map(SkinOption::name).toList().containsAll(request.values().keySet())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "이 스킨에 없는 설정입니다.");
        }
        var text = SkinOptionValues.text(values);
        board.useSkinOptions(text);
        auditRecorder.recordAdminAction(AuditAction.BOARD_SKIN_OPTIONS_UPDATE, String.valueOf(boardId),
                "skin=" + skin.id() + ", " + text.replace("\n", ", "));
        return view(board);
    }

    /** Only between boards of one skin that has settings; another skin's would mean nothing here. */
    @EventListener
    public void onBoardCopy(BoardCopyEvent event) {
        if (!event.copy().skinOptions()) {
            return;
        }
        var from = board(event.copy().from());
        if (from.getSkin().equals(board(event.boardId()).getSkin()) && !skins.of(from.getSkin()).options().isEmpty()) {
            save(event.boardId(), new SkinOptionsRequest(view(from).options().stream()
                    .collect(Collectors.toMap(SkinOptionsView.Item::name, SkinOptionsView.Item::value))));
        }
    }

    /** A group a board's setting names stays: without it nobody would be let in, and nothing would say why. */
    @EventListener
    public void onGroupDeleted(MemberGroupDeletedEvent event) {
        for (var board : boards.findAll()) {
            var skin = skins.of(board.getSkin());
            for (var option : skin.options()) {
                if (option.isGroup() && skin.optionValues(board).number(option.name()) == event.id()) {
                    throw new BusinessException(HttpStatus.CONFLICT, "게시판 '" + board.getName() + "'의 스킨 설정("
                            + option.label() + ")에서 쓰는 그룹입니다. 그 설정을 먼저 바꾸세요.");
                }
            }
        }
    }

    /** The groups to pick from, none first; empty for a number. */
    private List<SkinOptionsView.Choice> choices(SkinOption option) {
        if (!option.isGroup()) {
            return List.of();
        }
        var choices = new ArrayList<SkinOptionsView.Choice>();
        choices.add(new SkinOptionsView.Choice(0, option.nobody()));
        groups.findAll().forEach(group -> choices.add(new SkinOptionsView.Choice(group.id(),
                group.active() ? group.name() : group.name() + " (꺼짐)")));
        return choices;
    }

    private SkinOptionsView view(Board board) {
        var skin = skins.of(board.getSkin());
        var values = skin.optionValues(board);
        return new SkinOptionsView(skin.id(), skin.label(), requireOptions(skin).stream()
                .map(option -> new SkinOptionsView.Item(option.name(), option.label(), option.min(), option.max(),
                        values.number(option.name()), choices(option), option.note()))
                .toList());
    }

    /** 409 for a board whose skin keeps no settings. */
    private static List<SkinOption> requireOptions(BoardSkin skin) {
        if (skin.options().isEmpty()) {
            throw new BusinessException(HttpStatus.CONFLICT, "이 게시판의 스킨에는 설정이 없습니다.");
        }
        return skin.options();
    }

    private Board board(Long boardId) {
        return boards.findById(boardId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "게시판을 찾을 수 없습니다."));
    }
}
