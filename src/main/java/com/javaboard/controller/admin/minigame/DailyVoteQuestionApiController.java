package com.javaboard.controller.admin.minigame;

import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.minigame.MiniGameAdminService;
import com.javaboard.service.minigame.vote.DailyVoteQuestionDesk;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu(MiniGameAdminService.MENU)
@RestController
@RequestMapping("/api/admin/minigames/vote/questions")
@Tag(name = "Admin - Mini Games", description = "A vs B에 미리 넣어 둔 질문 API")
public class DailyVoteQuestionApiController {

    /** The two choices of a new question. */
    public record NewQuestion(String choiceA, String choiceB) {
    }

    private final DailyVoteQuestionDesk desk;

    public DailyVoteQuestionApiController(DailyVoteQuestionDesk desk) {
        this.desk = desk;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "질문 추가", description = "맨 위에 넣어 다음 차례가 됨. 같은 질문이 있으면 409.")
    public void add(@RequestBody NewQuestion question) {
        desk.add(question.choiceA(), question.choiceB());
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
