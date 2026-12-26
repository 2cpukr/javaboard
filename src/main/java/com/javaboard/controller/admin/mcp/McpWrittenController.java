package com.javaboard.controller.admin.mcp;

import com.javaboard.controller.admin.AdminListPage;
import com.javaboard.controller.admin.AdminPage;
import com.javaboard.dto.board.AiWrittenFilter;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.board.AiWrittenPosts;
import com.javaboard.service.mcp.McpAdminService;
import com.javaboard.service.mcp.McpWrittenApps;
import com.javaboard.service.member.LogPersonalViewService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;

/** AI로 쓴 글·댓글 (under the MCP menu): which app wrote what for whom, and deleting the ones picked. */
@AdminMenu(McpAdminService.MENU)
@AdminPage
public class McpWrittenController {

    private static final String PATH = "/admin/mcp/written";

    /** The posts, or the {@code comments}, to delete. */
    public record DeleteRequest(boolean comments,
                                @NotEmpty @Size(max = AiWrittenPosts.PAGE_SIZE) List<@NotNull Long> ids) {
    }

    /** The screen's conditions, and the id under which to go on ({@link AiWrittenPosts#deleteFound}). */
    public record DeleteFoundRequest(@NotNull @Valid AiWrittenFilter filter, @NotNull Long below) {
    }

    private final AiWrittenPosts written;
    private final McpWrittenApps apps;
    private final LogPersonalViewService personal;

    public McpWrittenController(AiWrittenPosts written, McpWrittenApps apps, LogPersonalViewService personal) {
        this.written = written;
        this.apps = apps;
        this.personal = personal;
    }

    @GetMapping(value = PATH, produces = MediaType.TEXT_HTML_VALUE)
    public String page(@RequestParam(required = false) String type, @RequestParam(required = false) Long app,
                       @RequestParam(required = false) Long board, @RequestParam(required = false) String member,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                       @RequestParam(defaultValue = "1") int page, Authentication authentication, Model model) {
        var all = apps.all();
        var chosen = all.stream().filter(one -> one.id().equals(app)).findFirst().orElse(null);
        var filter = new AiWrittenFilter(AiWrittenFilter.COMMENTS.equals(type), chosen == null ? null : app, board, member, from, to);
        AdminListPage.show(model, "written", page,
                number -> written.page(authentication, filter, chosen == null ? null : chosen.ids(), number));
        model.addAttribute("newest", filter.narrowed()
                ? written.newest(authentication, filter, chosen == null ? null : chosen.ids()) : null);
        var byId = new HashMap<Long, McpWrittenApps.App>();
        all.forEach(one -> one.ids().forEach(id -> byId.put(id, one)));
        model.addAttribute("apps", all);
        model.addAttribute("appsById", byId);
        model.addAttribute("boards", written.boards(authentication));
        model.addAttribute("filter", filter);
        model.addAttribute("path", PATH);
        return "admin/mcp-written";
    }

    @PostMapping(value = "/api/admin/mcp/written/delete", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public AiWrittenPosts.Deleted delete(@Valid @RequestBody DeleteRequest request, Authentication authentication,
                                         @AuthenticationPrincipal DatabaseUserPrincipal admin) {
        return written.delete(authentication, admin.getUserId(), request.comments(), request.ids());
    }

    @PostMapping(value = "/api/admin/mcp/written/delete-found", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public AiWrittenPosts.Step deleteFound(@Valid @RequestBody DeleteFoundRequest request, Authentication authentication,
                                           @AuthenticationPrincipal DatabaseUserPrincipal admin) {
        var app = request.filter().app();
        // An app that is not there any more finds nothing, rather than every app's.
        var ids = app == null ? null : apps.all().stream().filter(one -> one.id().equals(app)).findFirst()
                .map(McpWrittenApps.App::ids).orElse(List.of());
        return written.deleteFound(authentication, admin.getUserId(), request.filter(), ids, request.below());
    }

    /** "개인정보 보기" on a row: its member's nickname whole, audited and limited. */
    @PostMapping(value = "/api/admin/mcp/written/{type}/{id}/personal", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public LogPersonal personal(@PathVariable String type, @PathVariable Long id, Authentication authentication) {
        boolean comment = AiWrittenFilter.COMMENTS.equals(type);
        return personal.show(comment ? "mcp-written-comments" : "mcp-written-articles", id,
                row -> written.personal(authentication, comment, row));
    }
}
