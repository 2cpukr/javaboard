package com.javaboard.controller.admin.minigame;

import com.javaboard.controller.board.AttachmentController;
import com.javaboard.controller.board.FileResponses;
import com.javaboard.domain.minigame.vote.VoteChoice;
import com.javaboard.dto.minigame.vote.DailyVotePhotoChange;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.attachment.ThumbnailQueue;
import com.javaboard.service.minigame.MiniGameAdminService;
import com.javaboard.service.minigame.vote.DailyVotePhotos;
import com.javaboard.service.minigame.vote.DailyVoteQuestionDesk;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@AdminMenu(MiniGameAdminService.MENU)
@RestController
@RequestMapping("/api/admin/minigames/vote/questions")
@Tag(name = "Admin - Mini Games", description = "A vs B에 미리 넣어 둔 질문 API")
public class DailyVoteQuestionApiController {

    /**
     * The two choices as typed, with a new photo of either side or {@code true} for one that goes.
     */
    public record QuestionForm(String choiceA, String choiceB, MultipartFile filesA, MultipartFile filesB,
                               Boolean photoGoneA, Boolean photoGoneB) {

        List<DailyVotePhotoChange> photos() {
            return List.of(new DailyVotePhotoChange(VoteChoice.A, filesA, Boolean.TRUE.equals(photoGoneA)),
                    new DailyVotePhotoChange(VoteChoice.B, filesB, Boolean.TRUE.equals(photoGoneB)));
        }
    }

    private final DailyVoteQuestionDesk desk;
    private final DailyVotePhotos photos;
    private final ThumbnailQueue thumbnails;

    public DailyVoteQuestionApiController(DailyVoteQuestionDesk desk, DailyVotePhotos photos, ThumbnailQueue thumbnails) {
        this.desk = desk;
        this.photos = photos;
        this.thumbnails = thumbnails;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "질문 추가", description = "맨 위에 넣어 다음 차례가 됨. A와 B에 사진 하나씩(선택). 같은 질문이 있으면 409.")
    public void add(@ModelAttribute QuestionForm question, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        desk.add(principal.getUserId(), question.choiceA(), question.choiceB(), question.photos());
    }

    /** {@code seenA}, {@code seenB}: what the question said when it was opened to be changed. */
    @PostMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "질문 고치기", description = "아직 쓰지 않은 것의 글자와 사진. 그 사이 다른 곳에서 바뀌었으면 409.")
    public void edit(@PathVariable Long id, @RequestParam String seenA, @RequestParam String seenB,
                     @ModelAttribute QuestionForm question, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        desk.edit(principal.getUserId(), id, seenA, seenB, question.choiceA(), question.choiceB(), question.photos());
    }

    @GetMapping("/photos/{photoId}")
    @Operation(summary = "질문의 사진", description = "게임이 꺼져 있어도 보임. size=small은 작은 사본.")
    public ResponseEntity<Resource> photo(@PathVariable Long photoId, @RequestParam(required = false) String size) {
        thumbnails.await(DailyVotePhotos.THUMBNAILS, photoId);
        return FileResponses.shown(photos.sendOfQuestion(photoId, AttachmentController.SMALL.equals(size)));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "질문 삭제", description = "아직 쓰지 않은 것만. 마지막 하나는 409.")
    public void delete(@PathVariable Long id) {
        desk.delete(id);
    }

    /** Sent by site-ui/sort-rows.js as a form. */
    @PostMapping("/{id}/move")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "질문 순서 바꾸기", description = "before 질문의 앞으로, 없으면 맨 뒤로.")
    public void move(@PathVariable Long id, @RequestParam(required = false) Long before) {
        desk.move(id, before);
    }

    @PostMapping("/{id}/again")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "이미 쓴 질문 다시 넣기", description = "맨 뒤에 넣음.")
    public void again(@PathVariable Long id) {
        desk.useAgain(id);
    }
}
