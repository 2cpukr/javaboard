package com.javaboard.controller.app.message;

import com.javaboard.service.request.CheckedForms;
import com.javaboard.dto.app.AppMessageCompose;
import com.javaboard.dto.app.AppMessagePage;
import com.javaboard.dto.app.AppMessageView;
import com.javaboard.dto.message.MessageBox;
import com.javaboard.dto.message.MessageForm;
import com.javaboard.dto.message.MessageReply;
import com.javaboard.dto.message.MessageSearch;
import com.javaboard.dto.common.AccountRules;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.message.MessageBoxNotice;
import com.javaboard.service.message.MessageKeeping;
import com.javaboard.service.message.MessagePhotos;
import com.javaboard.service.message.MessageQueryService;
import com.javaboard.service.message.MessageService;
import com.javaboard.service.message.MessageSettings;
import com.javaboard.service.message.MessageWriting;
import com.javaboard.service.report.MessageReportService;
import com.javaboard.service.request.RequestKeys;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/**
 * The member's messages in the app: the same boxes, rules and limits as the web's message pages (daily limit, posting
 * limits for new members, blocks, banned words). A message notification opens here by its message id.
 */
@RestController
@RequestMapping(value = "/api/v1/messages", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - Messages", description = "회원 앱: 쪽지함, 읽기, 보내기, 지우기")
public class AppMessageController {

    private final MessageQueryService queries;
    private final MessageService messages;
    private final MessageSettings settings;
    private final CheckedForms forms;
    private final RequestKeys once;
    private final MemberDisplayNames names;
    private final MessageKeeping keeping;
    private final MessageReportService reports;
    private final MessageWriting writing;
    private final MessageBoxNotice notice;
    private final MessagePhotos photos;

    public AppMessageController(MessageQueryService queries, MessageService messages, MessageSettings settings,
                                CheckedForms forms, MemberDisplayNames names, MessageKeeping keeping, RequestKeys once,
                                MessageReportService reports, MessageWriting writing, MessageBoxNotice notice,
                                MessagePhotos photos) {
        this.photos = photos;
        this.writing = writing;
        this.notice = notice;
        this.reports = reports;
        this.once = once;
        this.names = names;
        this.keeping = keeping;
        this.queries = queries;
        this.messages = messages;
        this.settings = settings;
        this.forms = forms;
    }

    /** How many messages were sent, one per recipient. */
    public record Sent(int sent) {
    }

    @GetMapping
    @Operation(summary = "쪽지함", description = "box=inbox(받은 쪽지함, 기본), sent(보낸 쪽지함) 또는 kept(보관함: 받은·보낸 쪽지 중 "
            + "보관한 것, 보관 기간이 지나도 지우지 않음; 행의 received로 구분). 검색 field=TITLE_CONTENT·TITLE·CONTENT·NICKNAME(상대 닉네임 전체), q")
    public AppMessagePage list(@RequestParam(defaultValue = "inbox") String box,
                               @RequestParam(defaultValue = "1") int page,
                               @RequestParam(required = false) MessageSearch.Field field,
                               @RequestParam(required = false) String q,
                               @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        var which = MessageBox.ofPath(box);
        Long userId = principal.getUserId();
        long unread = queries.recountUnread(userId);
        return AppMessagePage.of(queries.page(userId, which, page, new MessageSearch(field, q)), unread, notice.of(which));
    }

    @GetMapping("/unread-count")
    @Operation(summary = "안 읽은 쪽지 수")
    public Map<String, Long> unread(@AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return Map.of("unread", queries.unreadCount(principal.getUserId()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "쪽지 읽기", description = "받은 쪽지는 읽음으로 바뀝니다")
    public AppMessageView view(@PathVariable Long id, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        var message = queries.open(principal.getUserId(), id);
        return AppMessageView.of(message, reports.enabled(), photos.of(id, message.photoGroupId()));
    }

    @GetMapping("/compose")
    @Operation(summary = "쪽지 쓰기 화면 값", description = "to: 받는 사람 닉네임, toKey: 받는 사람 공개 ID(글·댓글의 authorKey, "
            + "to 대신; 없는 회원은 404), reply: 답장할 쪽지 번호(제목 \"Re: ...\"). "
            + "지금 한 통도 보낼 수 없으면(가입 뒤 기다림, 하루 한도) 429와 까닭")
    public AppMessageCompose compose(@RequestParam(required = false) String to,
                                     @RequestParam(required = false) String toKey,
                                     @RequestParam(required = false) Long reply,
                                     @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        messages.requireOpen(principal.getUserId());
        var recipient = toKey != null ? names.nicknameByPublicId(toKey) : to;
        var answer = reply == null ? MessageReply.NONE : writing.reply(principal.getUserId(), reply);
        var form = new MessageForm(recipient == null ? List.of() : List.of(recipient), answer.title());
        return new AppMessageCompose(form.getRecipients(), form.getTitle(), MessageForm.MAX_RECIPIENTS, settings.dailyLimit(),
                settings.composeNotice(), reply == null ? writing.recent(principal.getUserId()) : List.of(), answer.quote(),
                photos.maxCount(), photos.maxBytes());
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "쪽지 보내기", description = "recipients(닉네임, 최대 10명, 사람마다 따로 1통), title, content. "
            + "웹과 같은 검사(하루 한도 429, 금지어·길이 400, 받을 수 없는 닉네임 400)." + RequestKeys.DOCS)
    public Sent send(@RequestBody MessageForm form,
                     @RequestHeader(name = RequestKeys.HEADER, required = false) String key,
                     @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return sent(form, key, principal);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "쪽지 보내기(사진과 함께)", description = "multipart: message(JSON, 쪽지 보내기와 같은 칸)와 files(사진 여러 "
            + "장, 쓰기 화면 값의 photoMax장까지, 한 장 photoMaxBytes까지). 하루 업로드 한도에 들어가고, 사진의 위치 정보(GPS)는 지워서 "
            + "저장합니다." + RequestKeys.DOCS)
    public Sent sendWithPhotos(@RequestPart("message") MessageForm form,
                               @RequestPart(value = "files", required = false) List<MultipartFile> files,
                               @RequestHeader(name = RequestKeys.HEADER, required = false) String key,
                               @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        form.setFiles(files);
        return sent(form, key, principal);
    }

    private Sent sent(MessageForm form, String key, DatabaseUserPrincipal principal) {
        var checked = forms.checked(form);
        return once.once(principal.getUserId(), key, "message", Sent.class,
                () -> new Sent(messages.send(principal.getUserId(), checked)));
    }

    @GetMapping("/recipients/check")
    @Operation(summary = "받는 사람 확인", description = "이 닉네임에게 보낼 수 있는지만 알려 줍니다(없는 회원·탈퇴·차단은 모두 false)")
    public Map<String, Object> check(@RequestParam String nickname, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        var name = AccountRules.normalizeNickname(nickname);
        return Map.of("nickname", name, "available", !name.isEmpty() && messages.canSendTo(principal.getUserId(), name));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "쪽지 지우기", description = "내 쪽지함에서만 지웁니다(상대 쪽지함에는 남음)")
    public Map<String, Integer> delete(@PathVariable Long id, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return Map.of("count", messages.remove(principal.getUserId(), List.of(id)));
    }

    @PostMapping(value = "/keep", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "쪽지 보관·보관 해제", description = "{\"ids\": [1, 2], \"keep\": true}(keep=false면 보관 해제, 기본 true). "
            + "보관한 쪽지는 보관 기간이 지나도 지우지 않습니다. 내 쪽지만 바뀌고 그 수를 돌려줍니다. 보관 한도를 넘으면 409")
    public Map<String, Integer> keep(@RequestBody KeepRequest body, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return Map.of("count", keeping.keep(principal.getUserId(), body.ids() == null ? List.of() : body.ids(),
                body.keep() == null || body.keep()));
    }

    /** The messages to keep, and whether to keep them ({@code null} means keep). */
    public record KeepRequest(List<Long> ids, Boolean keep) {
    }

    @PostMapping(value = "/delete", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "쪽지 여러 개 지우기", description = "{\"ids\": [1, 2]}")
    public Map<String, Integer> deleteAll(@RequestBody Map<String, List<Long>> body,
                                          @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        var ids = body.get("ids");
        return Map.of("count", messages.remove(principal.getUserId(), ids == null ? List.of() : ids));
    }
}
