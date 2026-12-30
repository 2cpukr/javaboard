package com.javaboard.controller.admin.answer;

import com.javaboard.dto.answer.AnswerBoardsRequest;
import com.javaboard.dto.answer.AnswerLimitsRequest;
import com.javaboard.dto.answer.AnswerTry;
import com.javaboard.dto.answer.AnswerTryRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.answer.AnswerAdminService;
import com.javaboard.service.answer.AnswerTryOut;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu(AnswerAdminService.MENU)
@RestController
@RequestMapping("/api/admin/ai-answers")
@Tag(name = "Admin - AI answers", description = "AI 답 보기 API (최고 관리자)")
public class AnswerApiController {

    private final AnswerAdminService service;
    private final AnswerTryOut tryOut;

    public AnswerApiController(AnswerAdminService service, AnswerTryOut tryOut) {
        this.service = service;
        this.tryOut = tryOut;
    }

    @PutMapping(value = "/boards", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "쓸 게시판 저장", description = "게시판마다 버튼을 볼 사람. 켠 게시판의 글은(비밀글 포함) 개인정보를 지우고 바깥 AI로 보내 벡터로 만들고, 끄면 1분 안에 벡터를 지웁니다. "
            + "바뀐 게시판마다 AI_ANSWER_BOARD_UPDATE로 감사 기록됩니다.")
    public void choose(@RequestBody AnswerBoardsRequest request) {
        service.choose(request);
    }

    @PutMapping(value = "/limits", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "하루 한도 저장", description = "한 회원의 하루 답 수(1~1000)와 사이트 전체의 하루 답 수(1~100000). 바뀌면 SITE_SETTING_UPDATE로 감사 기록됩니다.")
    public void limit(@RequestBody AnswerLimitsRequest request) {
        service.limit(request);
    }

    @PostMapping("/rebuild")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "벡터 모두 다시 만들기", description = "저장한 벡터를 모두 지웁니다. 1분마다 조금씩 다시 만들고, 비용이 다시 듭니다. AI_ANSWER_REBUILD로 감사 기록됩니다.")
    public void rebuild() {
        service.rebuild();
    }

    @PostMapping(value = "/try", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "AI 답 시험", description = "검색어로 찾은 글과 찾은 방법, AI의 답. 회원의 하루 횟수에는 넣지 않고 호출 수만 사용 통계에 셉니다.")
    public AnswerTry tryOut(@RequestBody AnswerTryRequest request) {
        return tryOut.ask(request);
    }
}
