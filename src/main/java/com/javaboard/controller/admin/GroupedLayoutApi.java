package com.javaboard.controller.admin;

import com.javaboard.dto.common.GroupRequest;
import com.javaboard.dto.common.PlaceRequest;
import com.javaboard.service.common.GroupedLayoutOperations;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.Map;

/**
 * The API of an admin screen arranged in groups, under the subclass's {@code @RequestMapping} base: {@code PATCH
 * /{key}/place}, {@code POST /groups}, {@code PATCH /groups/{id}}, {@code DELETE /groups/{id}}. The subclass carries
 * its {@code @AdminMenu}, security and tag and hands over its service. CSRF tokens are required.
 */
public abstract class GroupedLayoutApi {

    private final GroupedLayoutOperations layout;

    protected GroupedLayoutApi(GroupedLayoutOperations layout) {
        this.layout = layout;
    }

    @PatchMapping(value = "/{key}/place", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "위치 변경", description = "direction이 있으면 그룹 안에서 한 칸 이동, 없으면 groupId 그룹(null이면 그룹 없음)의 before 앞으로, before가 없으면 끝으로.")
    public void place(@PathVariable String key, @RequestBody PlaceRequest request) {
        layout.place(key, request);
    }

    @PostMapping(value = "/groups", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "그룹 만들기", description = "맨 뒤에 추가합니다. 이름이 겹치면 409.")
    public Map<String, Long> createGroup(@Valid @RequestBody GroupRequest request) {
        return Map.of("id", layout.createGroup(request));
    }

    @PatchMapping(value = "/groups/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "그룹 이름 변경 또는 이동", description = "direction이 있으면 한 칸, position이 있으면 그 자리로 이동, 없으면 name으로 이름을 바꿉니다.")
    public void updateGroup(@PathVariable Long id, @Valid @RequestBody GroupRequest request) {
        layout.updateGroup(id, request);
    }

    @DeleteMapping("/groups/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "그룹 삭제", description = "그룹의 항목은 그룹 없음(미분류)의 끝으로 옮겨집니다.")
    public void deleteGroup(@PathVariable Long id) {
        layout.deleteGroup(id);
    }
}
