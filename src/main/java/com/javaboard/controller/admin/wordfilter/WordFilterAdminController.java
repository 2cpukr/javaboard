package com.javaboard.controller.admin.wordfilter;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.wordfilter.WordFilterListView;
import com.javaboard.dto.wordfilter.WordFilterUpdateRequest;
import com.javaboard.dto.wordfilter.WordScanResult;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.wordfilter.WordFilterAdminService;
import com.javaboard.service.wordfilter.WordScanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@AdminMenu("word-filter")
@RestController
@RequestMapping("/api/admin/word-filter")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Word filter", description = "금지어·허용어 관리 API")
public class WordFilterAdminController {

    private final WordFilterAdminService wordFilter;
    private final WordScanService wordScan;

    public WordFilterAdminController(WordFilterAdminService wordFilter, WordScanService wordScan) {
        this.wordFilter = wordFilter;
        this.wordScan = wordScan;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "금지어 목록 조회")
    @ApiResponse(responseCode = "200", description = "조회 성공", useReturnTypeSchema = true)
    public List<WordFilterListView> findAll() {
        return wordFilter.all();
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "금지어 목록 수정",
            description = "글·댓글·쪽지·덕담 금지어(content), 닉네임 금지어(nickname), 허용어(allowed) 중 보낸 목록을 바꿉니다. "
                    + "띄어쓰기·특수문자·대소문자를 무시하고 단어가 포함되면 걸립니다. 쓰기 요청에는 CSRF 토큰이 필요합니다.")
    @ApiResponse(responseCode = "200", description = "수정 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "알 수 없는 목록, 글자 없는 단어, 너무 길거나 많은 단어",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    public List<WordFilterListView> update(@Valid @RequestBody WordFilterUpdateRequest request) {
        return wordFilter.update(request.lists());
    }

    @GetMapping(value = "/scan", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "저장된 글·댓글·닉네임에서 금지어 찾기",
            description = "고른 종류(kinds: article, comment, nickname)에서 지금 금지어 목록에 걸리는 것을 찾습니다(글·댓글은 최근 "
                    + "2만 개씩). 찾기만 하고 고치거나 저장하지 않습니다. 결과는 200건까지, 한 번에 한 찾기만 돕니다.")
    @ApiResponse(responseCode = "200", description = "찾기 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "고른 종류가 없거나 알 수 없음",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "다른 찾기가 진행 중",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    public WordScanResult scan(@RequestParam(required = false) List<String> kinds) {
        return wordScan.scan(kinds);
    }
}
