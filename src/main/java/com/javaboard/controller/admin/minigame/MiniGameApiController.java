package com.javaboard.controller.admin.minigame;

import com.javaboard.dto.common.NameCheck;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.minigame.MiniGameAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@AdminMenu(MiniGameAdminService.MENU)
@RestController
@RequestMapping("/api/admin/minigames")
@Tag(name = "Admin - Mini Games", description = "미니 게임 설정 API")
public class MiniGameApiController {

    private final MiniGameAdminService service;

    public MiniGameApiController(MiniGameAdminService service) {
        this.service = service;
    }

    @GetMapping(value = "/{game}/nickname", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "닉네임 확인", description = "회원을 닉네임으로 적는 설정(key)에 이 닉네임을 저장할 수 있는지. 안 되면 refused에 이유, 되면 null.")
    public NameCheck checkNickname(@PathVariable String game, @RequestParam String key, @RequestParam String nickname) {
        return NameCheck.of(() -> service.requireNickname(game, key, nickname));
    }

    @PutMapping(value = "/{game}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "미니 게임 설정 저장", description = "그 게임의 설정 키와 값. 바뀐 값만 저장하고 SITE_SETTING_UPDATE로 감사 기록됩니다. "
            + "다른 게임의 키는 400, 없는 게임은 404.")
    public void update(@PathVariable String game, @RequestBody Map<String, String> values) {
        service.update(game, values);
    }
}
