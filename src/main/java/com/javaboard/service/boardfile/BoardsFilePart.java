package com.javaboard.service.boardfile;

import com.javaboard.dto.board.BoardAdminView;
import com.javaboard.dto.board.BoardRequest;
import com.javaboard.dto.board.BoardWriteTexts;
import com.javaboard.dto.board.CategoryRequest;
import com.javaboard.dto.board.SkinOptionsRequest;
import com.javaboard.dto.point.BoardPointRules;
import com.javaboard.dto.settings.SettingsFileComparison.Board;
import com.javaboard.dto.settings.SettingsFileComparison.Boards;
import com.javaboard.dto.settings.SettingsFileComparison.Line;
import com.javaboard.dto.settings.SettingsFileComparison.Refused;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.attachment.BoardFileSizes;
import com.javaboard.service.board.BoardAdminService;
import com.javaboard.service.board.skin.BoardSkinChoices;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.board.skin.SkinOptionsService;
import com.javaboard.service.boardtext.BoardWriteTextService;
import com.javaboard.service.point.BoardPointSettingsService;
import com.javaboard.service.settings.SettingsFilePart;
import jakarta.validation.Valid;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotNull;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * The boards' settings in the settings file (사용자 결정 2026-12-29): what 다른 게시판 설정 복사 copies, except permissions, so
 * nothing in it names a person. No board is made: the administrator chooses which board here takes the settings of
 * which board in the file, and the others stay as they are. Saved by the services of the board screen.
 */
@Component
@Order(25)
class BoardsFilePart implements SettingsFilePart<BoardsFilePart.Content> {

    record Content(@NotNull List<@NotNull @Valid InFile> boards) {
    }

    /** A board's settings; {@code skinOptions} without the member groups some name, whose ids mean nothing elsewhere. */
    record InFile(@NotNull String name, @NotNull JsonNode settings, @NotNull List<@NotNull String> categories,
                  @NotNull @Valid BoardPointRules points, @NotNull @Valid BoardWriteTexts texts,
                  @NotNull Map<String, @NotNull Long> skinOptions) {
    }

    /** What one board here would get. */
    private record Change(List<Line> lines, List<Runnable> steps) {
    }

    private final BoardAdminService boards;
    private final BoardFileSettings settings;
    private final BoardPointSettingsService points;
    private final BoardWriteTextService texts;
    private final SkinOptionsService skinOptions;
    private final BoardSkins skins;
    private final BoardSkinChoices skinChoices;
    private final Validator validator;

    BoardsFilePart(BoardAdminService boards, BoardFileSettings settings, BoardPointSettingsService points,
                   BoardWriteTextService texts, SkinOptionsService skinOptions, BoardSkins skins,
                   BoardSkinChoices skinChoices, Validator validator) {
        this.boards = boards;
        this.settings = settings;
        this.points = points;
        this.texts = texts;
        this.skinOptions = skinOptions;
        this.skins = skins;
        this.skinChoices = skinChoices;
        this.validator = validator;
    }

    @Override
    public String key() {
        return "boards";
    }

    @Override
    public String title() {
        return "게시판 설정";
    }

    @Override
    public String note() {
        return boards.findAll().size() + "개. 스킨, 목록, 글쓰기, 첨부, 댓글, 포인트, 양식과 안내문, 카테고리 이름이 담깁니다. "
                + "게시판 관리자와 권한, 글은 담기지 않습니다.";
    }

    @Override
    public Class<Content> contentType() {
        return Content.class;
    }

    @Override
    public Content content() {
        var rules = points.allRules();
        return new Content(boards.findAll().stream().map(board -> new InFile(board.name(), settings.of(board),
                board.categories().stream().map(category -> category.name()).toList(),
                rules.getOrDefault(board.id(), BoardPointRules.NONE), texts.find(board.id()), numbers(board))).toList());
    }

    /** The board's skin settings that are numbers. */
    private Map<String, Long> numbers(BoardAdminView board) {
        if (skins.of(board.skin()).options().isEmpty()) {
            return Map.of();
        }
        return skinOptions.find(board.id()).options().stream().filter(option -> option.choices().isEmpty())
                .collect(Collectors.toMap(option -> option.name(), option -> option.value(), (a, b) -> a, LinkedHashMap::new));
    }

    @Override
    public Proposal propose(Content uploaded, Upload upload) {
        var here = new ArrayList<Board>();
        var refused = new ArrayList<Refused>();
        var steps = new ArrayList<Runnable>();
        for (var board : boards.findAll()) {
            var from = upload.boards().get(board.id());
            List<Line> lines = List.of();
            if (from != null) {
                if (from < 0 || from >= uploaded.boards().size()) {
                    throw new BusinessException(HttpStatus.BAD_REQUEST, "넣을 설정을 다시 고르세요.");
                }
                try {
                    var change = change(board, uploaded.boards().get(from));
                    lines = change.lines();
                    steps.addAll(change.steps());
                } catch (BusinessException refusal) {
                    refused.add(new Refused(title(), board.name(), refusal.getMessage()));
                }
            }
            here.add(new Board(board.id(), board.name(), board.code(), from, lines));
        }
        return new Proposal(title(), null, null, List.of(),
                new Boards(uploaded.boards().stream().map(InFile::name).toList(), here), refused,
                () -> steps.forEach(Runnable::run));
    }

    private Change change(BoardAdminView board, InFile from) {
        var lines = new ArrayList<Line>();
        var steps = new ArrayList<Runnable>();
        var added = missing(board, from.categories());
        var request = request(board, from, added);
        settings.differences(board, request).forEach((label, values) -> lines.add(new Line(label, values[0], values[1])));
        if (!added.isEmpty()) {
            lines.add(new Line("카테고리 더하기", null, String.join(", ", added)));
        }
        if (!lines.isEmpty()) {
            steps.add(() -> boards.update(board.id(), request));
        }
        var rules = points.rules(board.id());
        if (!rules.equals(from.points())) {
            pointLines(rules, from.points(), lines);
            steps.add(() -> points.save(board.id(), from.points()));
        }
        var written = texts.find(board.id());
        if (!written.equals(from.texts())) {
            textLines(written, from.texts(), lines);
            steps.add(() -> texts.save(board.id(), from.texts()));
        }
        skinOptions(board, request.skin(), from.skinOptions(), lines, steps);
        return new Change(lines, steps);
    }

    /** The board as its dialog would save it; 400 with the dialog's own message when a value is not allowed here. */
    private BoardRequest request(BoardAdminView board, InFile from, List<String> added) {
        var categories = new ArrayList<CategoryRequest>();
        board.categories().forEach(category -> categories.add(new CategoryRequest(category.id(), category.name())));
        added.forEach(name -> categories.add(new CategoryRequest(null, name)));
        BoardRequest request;
        try {
            request = settings.applied(board, from.settings(), categories);
        } catch (JacksonException unreadable) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "이 사이트에 없는 값이 들어 있습니다.");
        }
        validator.validate(request).stream().findFirst().ifPresent(broken -> {
            throw new BusinessException(HttpStatus.BAD_REQUEST, broken.getMessage());
        });
        BoardFileSizes.requirePossible(request);
        skinChoices.require(request.settings());
        return request;
    }

    /** The file's categories the board has none of that name for. */
    private static List<String> missing(BoardAdminView board, List<String> names) {
        var present = board.categories().stream().map(category -> category.name().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
        return names.stream().map(String::strip).filter(name -> present.add(name.toLowerCase(Locale.ROOT))).toList();
    }

    private static void pointLines(BoardPointRules now, BoardPointRules then, List<Line> lines) {
        if (now.enabled() != then.enabled()) {
            lines.add(new Line("포인트 사용", now.enabled() ? "예" : "아니요", then.enabled() ? "예" : "아니요"));
        }
        number("글쓰기 포인트", now.write(), then.write(), lines);
        number("글 읽기 포인트", now.read(), then.read(), lines);
        number("댓글 쓰기 포인트", now.comment(), then.comment(), lines);
        number("글 삭제 포인트", now.articleDelete(), then.articleDelete(), lines);
        number("댓글 삭제 포인트", now.commentDelete(), then.commentDelete(), lines);
        number("추천 받기 포인트", now.recommended(), then.recommended(), lines);
    }

    private static void number(String label, long now, long then, List<Line> lines) {
        if (now != then) {
            lines.add(new Line(label, String.valueOf(now), String.valueOf(then)));
        }
    }

    private static void textLines(BoardWriteTexts now, BoardWriteTexts then, List<Line> lines) {
        if (now.templateEnabled() != then.templateEnabled()) {
            lines.add(new Line("글쓰기 양식 사용", now.templateEnabled() ? "예" : "아니요", then.templateEnabled() ? "예" : "아니요"));
        }
        if (!Objects.equals(now.template(), then.template())) {
            lines.add(new Line("글쓰기 양식", Objects.toString(now.template(), ""), Objects.toString(then.template(), "")));
        }
        lookLine("글쓰기 양식", now.templateDoc(), then.templateDoc(), lines);
        if (now.noticePosition() != then.noticePosition()) {
            lines.add(new Line("안내문 위치", now.noticePosition().label(), then.noticePosition().label()));
        }
        if (!Objects.equals(now.notice(), then.notice())) {
            lines.add(new Line("안내문", Objects.toString(now.notice(), ""), Objects.toString(then.notice(), "")));
        }
        lookLine("안내문", now.noticeDoc(), then.noticeDoc(), lines);
    }

    /** One of the two written in the web editor: what its words alone do not show. */
    private static void lookLine(String label, String now, String then, List<Line> lines) {
        if (!Objects.equals(now, then)) {
            lines.add(now != null && then != null ? new Line(label + " 꾸밈", "지금 모양", "파일의 모양")
                    : new Line(label + " 입력 방식", now == null ? "텍스트" : "웹편집기", then == null ? "텍스트" : "웹편집기"));
        }
    }

    /**
     * The numbers the board's skin (as it will be) keeps. A member group it names stays as it is here, and is nobody
     * after a change of skin until an administrator picks one.
     */
    private void skinOptions(BoardAdminView board, String skin, Map<String, Long> uploaded, List<Line> lines, List<Runnable> steps) {
        boolean stays = skin.equals(board.skin());
        var options = skins.of(skin).options();
        if (options.isEmpty()) {
            return;
        }
        var now = stays ? skinOptions.find(board.id()).options().stream()
                .collect(Collectors.toMap(option -> option.name(), option -> option.value())) : Map.<String, Long>of();
        var values = new LinkedHashMap<String, Long>();
        boolean changed = false;
        for (var option : options) {
            long before = now.getOrDefault(option.name(), option.defaultValue());
            long after = option.isGroup() ? before : uploaded.getOrDefault(option.name(), before);
            if (!option.allows(after)) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, option.label() + ": 쓸 수 없는 값입니다.");
            }
            number(option.label(), before, after, lines);
            if (option.isGroup() && !stays) {
                lines.add(new Line(option.label(), null, "적용한 뒤 직접 고르세요"));
            }
            changed |= before != after;
            values.put(option.name(), after);
        }
        if (changed || !stays) {
            steps.add(() -> skinOptions.save(board.id(), new SkinOptionsRequest(values)));
        }
    }
}
