package com.javaboard.controller.app.site;

import com.javaboard.controller.board.AttachmentController;
import com.javaboard.controller.board.FileResponses;
import com.javaboard.domain.minigame.vote.VoteChoice;
import com.javaboard.dto.app.AppDailyVoteView;
import com.javaboard.dto.app.AppDone;
import com.javaboard.dto.minigame.vote.DailyVoteForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.attachment.ThumbnailQueue;
import com.javaboard.service.minigame.MiniGamePlays;
import com.javaboard.service.minigame.vote.DailyVoteCandidates;
import com.javaboard.service.minigame.vote.DailyVoteMarks;
import com.javaboard.service.minigame.vote.DailyVotePhotos;
import com.javaboard.service.minigame.vote.DailyVoteQueryService;
import com.javaboard.service.minigame.vote.DailyVoteWaits;
import com.javaboard.service.minigame.vote.DailyVoting;
import com.javaboard.service.request.CheckedForms;
import com.javaboard.service.request.RequestKeys;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.core.io.Resource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * The daily vote in the app, with the web page's rules (DailyVoteController). Whoever is signed in here is a member: what
 * administrators do with a vs is on the web only. What is pressed answers with the message, if any, and the page after it.
 */
@RestController
@RequestMapping(value = AppDailyVoteController.PATH, produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - A vs B", description = "회원 앱: A vs B")
public class AppDailyVoteController {

    static final String PATH = "/api/v1/games/vote";

    /** Read by visitors too (see SecurityConfig); the page itself is among the games' ({@link AppMiniGameController#READ_PATHS}). */
    public static final String PHOTO_PATH = PATH + "/photos/*";

    private static final String AT = " page·missed·past는 조회와 같고, 응답 state는 그 화면의 새 상태.";
    private static final String CANDIDATE = "/candidates/{id}";

    private final DailyVoteQueryService query;
    private final DailyVoteWaits waits;
    private final DailyVoting voting;
    private final DailyVoteCandidates candidates;
    private final DailyVoteMarks marks;
    private final DailyVotePhotos photos;
    private final ThumbnailQueue thumbnails;
    private final CheckedForms forms;
    private final RequestKeys once;

    public AppDailyVoteController(DailyVoteQueryService query, DailyVoteWaits waits, DailyVoting voting, DailyVoteCandidates candidates,
                                  DailyVoteMarks marks, DailyVotePhotos photos, ThumbnailQueue thumbnails, CheckedForms forms,
                                  RequestKeys once) {
        this.query = query;
        this.waits = waits;
        this.voting = voting;
        this.candidates = candidates;
        this.marks = marks;
        this.photos = photos;
        this.thumbnails = thumbnails;
        this.forms = forms;
        this.once = once;
    }

    /** What part of the page the app shows, as the web's {@code ?page=&missed=&past=}. */
    public record At(Integer page, Boolean missed, String past) {
    }

    public record Vote(Long vote, VoteChoice choice) {
    }

    /** The words of a vs, and which side's photo goes when it is changed. */
    public record Words(String choiceA, String choiceB, Boolean photoGoneA, Boolean photoGoneB) {
    }

    /** {@code seen}: how often the vs had been changed when the member saw it. */
    public record Recommend(boolean on, int seen) {
    }

    public record Report(int seen) {
    }

    /** What a request sent again gets. */
    record Sent(String message) {
    }

    @GetMapping
    @Operation(summary = "A vs B", description = "로그인하지 않아도 봅니다. page(1부터)는 올라온 vs의 쪽, missed=true면 미진행, past=all이면 지난 vs를 "
            + "더 많이. 꺼져 있으면 404")
    public AppDailyVoteView page(At at, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return view(at, principal == null ? null : principal.getUserId());
    }

    @GetMapping(value = "/photos/{id}", produces = MediaType.ALL_VALUE)
    @Operation(summary = "vs의 사진", description = "size=small이면 작은 사진. 비밀로 닫힌 vs의 사진은 올린 회원만(아니면 404)")
    public ResponseEntity<Resource> photo(@PathVariable Long id, @RequestParam(required = false) String size,
                                          @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        thumbnails.await(DailyVotePhotos.THUMBNAILS, id);
        return FileResponses.shown(photos.send(id, AttachmentController.SMALL.equals(size), principal == null ? null : principal.getUserId(), false));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "고르기", description = "{vote: today.id, choice: A 또는 B}. 한 번만, 바꿀 수 없음(409). 그사이 vs가 바뀌었으면 409." + AT)
    public AppDone<AppDailyVoteView> vote(@RequestBody Vote chosen, At at, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        if (chosen.vote() == null || chosen.choice() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "하나를 골라 주세요.");
        }
        return done(at, principal, null, () -> voting.vote(principal.getUserId(), chosen.vote(), chosen.choice()));
    }

    @PostMapping(value = "/candidates", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "vs 올리기", description = "multipart: words(JSON {choiceA, choiceB}, 한쪽 15자까지)와 photoA·photoB(없어도 됨). "
            + "7일에 하나, 새 회원은 며칠 뒤부터(409), 같은 vs가 있으면 409." + AT + RequestKeys.DOCS)
    public AppDone<AppDailyVoteView> add(@RequestPart("words") Words words, @RequestPart(value = "photoA", required = false) MultipartFile photoA,
                                         @RequestPart(value = "photoB", required = false) MultipartFile photoB, At at,
                                         @RequestHeader(name = RequestKeys.HEADER, required = false) String key,
                                         @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        var form = forms.checked(form(words, photoA, photoB));
        var sent = once.once(principal.getUserId(), key, "vote", Sent.class, () -> {
            candidates.add(principal.getUserId(), form.getChoiceA(), form.getChoiceB(), form.photos());
            return new Sent("vs를 올렸습니다.");
        });
        return new AppDone<>(sent.message(), view(at, principal.getUserId()));
    }

    @PutMapping(value = CANDIDATE, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "내 vs 고치기", description = "올리기와 같은 값. photoGoneA·photoGoneB가 true면 그쪽 사진을 지우고, 사진을 보내면 바꿉니다. "
            + "추천이나 신고를 받은 뒤에는 409." + AT)
    public AppDone<AppDailyVoteView> edit(@PathVariable Long id, @RequestPart("words") Words words,
                                          @RequestPart(value = "photoA", required = false) MultipartFile photoA,
                                          @RequestPart(value = "photoB", required = false) MultipartFile photoB, At at,
                                          @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        var form = forms.checked(form(words, photoA, photoB));
        return done(at, principal, "vs를 고쳤습니다.",
                () -> candidates.edit(principal.getUserId(), id, form.getChoiceA(), form.getChoiceB(), form.photos()));
    }

    @DeleteMapping(CANDIDATE)
    @Operation(summary = "내 vs 지우기", description = "걸리기 전이거나 미진행일 때." + AT)
    public AppDone<AppDailyVoteView> delete(@PathVariable Long id, At at, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return done(at, principal, "vs를 지웠습니다.", () -> candidates.deleteOwn(principal.getUserId(), id));
    }

    @PostMapping(value = CANDIDATE + "/recommend", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "vs 추천", description = "{on: true면 추천, false면 취소, seen: 그 vs의 edits}. 하루 횟수를 넘거나 새 회원이면 409." + AT)
    public AppDone<AppDailyVoteView> recommend(@PathVariable Long id, @RequestBody Recommend mark, At at,
                                               @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return done(at, principal, null, () -> marks.recommend(principal.getUserId(), id, mark.on(), mark.seen()));
    }

    @PostMapping(value = CANDIDATE + "/report", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "vs 신고", description = "{seen: 그 vs의 edits, 지금 걸린 vs는 0}. 보내기 전에 askReport를 묻습니다." + AT)
    public AppDone<AppDailyVoteView> report(@PathVariable Long id, @RequestBody Report report, At at,
                                            @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return done(at, principal, "신고했습니다.", () -> marks.report(principal.getUserId(), id, report.seen()));
    }

    private static DailyVoteForm form(Words words, MultipartFile photoA, MultipartFile photoB) {
        var form = new DailyVoteForm();
        form.setChoiceA(words.choiceA());
        form.setChoiceB(words.choiceB());
        form.setPhotoGoneA(Boolean.TRUE.equals(words.photoGoneA()));
        form.setPhotoGoneB(Boolean.TRUE.equals(words.photoGoneB()));
        form.setFilesA(photoA);
        form.setFilesB(photoB);
        return form;
    }

    private AppDone<AppDailyVoteView> done(At at, DatabaseUserPrincipal principal, String message, Runnable action) {
        try {
            action.run();
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(HttpStatus.CONFLICT, MiniGamePlays.BUSY);
        }
        return new AppDone<>(message, view(at, principal.getUserId()));
    }

    private AppDailyVoteView view(At at, Long userId) {
        boolean missed = Boolean.TRUE.equals(at.missed());
        var wait = userId == null || missed ? null : waits.candidate(userId).orElse(null);
        return AppDailyVoteView.of(query.view(userId, false, at.page() == null ? 1 : at.page(), missed, at.past() != null), wait);
    }
}
