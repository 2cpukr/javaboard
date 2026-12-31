package com.javaboard.controller.admin.attendance;

import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.attendance.AttendanceAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@AdminMenu(AttendanceAdminService.MENU)
@RestController
@RequestMapping("/api/admin/attendance")
@Tag(name = "Admin - Attendance", description = "출석체크 설정 API")
public class AttendanceApiController {

    private final AttendanceAdminService admin;

    public AttendanceApiController(AttendanceAdminService admin) {
        this.admin = admin;
    }

    @PutMapping(value = "/settings", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "출석체크 설정 저장", description = "설정 키와 값. 바뀐 값만 저장하고 SITE_SETTING_UPDATE로(키 이름만) 감사 기록됩니다. "
            + "CSRF 토큰이 필요합니다.")
    public void update(@RequestBody Map<String, String> values) {
        admin.update(values);
    }
}
