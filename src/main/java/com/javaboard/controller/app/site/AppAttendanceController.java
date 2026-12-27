package com.javaboard.controller.app.site;

import com.javaboard.service.request.CheckedForms;
import com.javaboard.dto.app.AppAttendanceView;
import com.javaboard.dto.attendance.AttendanceForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.attendance.AttendanceGames;
import com.javaboard.service.attendance.AttendanceQueryService;
import com.javaboard.service.attendance.AttendanceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 출석체크 in the app with the web's rules (/attendance): everyone reads the page, members attend once a day and may
 * delete their own greeting. 404 while attendance is off.
 */
@RestController
@Tag(name = "App - Attendance", description = "회원 앱: 출석체크")
public class AppAttendanceController {

    public static final String PATH = "/api/v1/attendance";

    private final AttendanceQueryService query;
    private final AttendanceService attendance;
    private final AttendanceGames games;
    private final CheckedForms forms;

    public AppAttendanceController(AttendanceQueryService query, AttendanceService attendance, AttendanceGames games,
                                   CheckedForms forms) {
        this.query = query;
        this.attendance = attendance;
        this.games = games;
        this.forms = forms;
    }

    @GetMapping(value = PATH, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "출석체크 화면", description = "month(yyyy-MM, 없으면 이번 달)의 달력, date(yyyy-MM-dd, 없으면 오늘)의 출석 목록 "
            + "page쪽, 오늘 내 출석(attend, 비회원은 null), 출석 방식(game)과 방법, 이번 주 순위. 누구나. 출석체크가 꺼지면 404")
    public AppAttendanceView page(@RequestParam(required = false) String month, @RequestParam(required = false) String date,
                                  @RequestParam(defaultValue = "1") int page,
                                  @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        if (!query.enabled()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "출석체크를 사용하지 않습니다.");
        }
        return AppAttendanceView.of(query.page(principal == null ? null : principal.getUserId(), month, date, page),
                games.current());
    }

    @PostMapping(value = PATH, consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "출석하기", description = "greeting(덕담이나 문구), choice(가위바위보면 ROCK·SCISSORS·PAPER). 하루 한 번, 웹과 같은 "
            + "규칙(거부는 400·409와 그대로 보일 문구). 끝나면 오늘 결과가 든 출석체크 화면을 돌려줌")
    public AppAttendanceView attend(@RequestBody AttendanceForm form, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                    HttpServletRequest request) {
        forms.checked(form);
        attendance.attend(principal.getUserId(), form.getGreeting(), form.getChoice(), request.getRemoteAddr());
        return page(null, null, 1, principal);
    }

    @DeleteMapping(PATH + "/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "내 덕담 지우기", description = "받은 포인트를 돌려놓고 그날은 다시 출석할 수 없음(웹과 같음)")
    public void delete(@PathVariable Long id, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        attendance.deleteOwn(principal.getUserId(), id);
    }
}
