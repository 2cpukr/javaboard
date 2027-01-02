package com.javaboard.controller.admin.board;

import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.board.skin.LatestSkins;
import com.javaboard.controller.admin.AdminPage;
import com.javaboard.dto.board.BoardRequest;
import com.javaboard.service.attachment.AttachmentLimits;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.dto.board.BoardGroupAdminView;
import com.javaboard.service.board.BoardAdminService;
import com.javaboard.service.board.BoardGroupAdminService;
import com.javaboard.service.boardtext.BoardWriteTextService;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@AdminMenu(value = BoardAdminService.MENU, label = "게시판 관리", group = "게시판", order = 41,
        icon = "M20.25 8.511c.884.284 1.5 1.128 1.5 2.097v4.286c0 1.136-.847 2.1-1.98 2.193-.34.027-.68.052-1.02.072v3.091l-3-3c-1.354 0-2.694-.055-4.02-.163a2.115 2.115 0 0 1-.825-.242m9.345-8.334a2.126 2.126 0 0 0-.476-.095 48.64 48.64 0 0 0-8.048 0c-1.131.094-1.976 1.057-1.976 2.192v4.286c0 .837.46 1.58 1.155 1.951m9.345-8.334V6.637c0-1.621-1.152-3.026-2.76-3.235A48.455 48.455 0 0 0 11.25 3c-2.115 0-4.198.137-6.24.402-1.608.209-2.76 1.614-2.76 3.235v6.226c0 1.621 1.152 3.026 2.76 3.235.577.075 1.157.14 1.74.194V21l4.155-4.155")
@AdminPage
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
public class BoardPageController {

    private final BoardAdminService boards;
    private final BoardGroupAdminService groups;
    private final AttachmentLimits attachmentLimits;
    private final BoardSkins skins;
    private final LatestSkins latestSkins;
    private final BoardWriteTextService writeTexts;

    public BoardPageController(BoardAdminService boards, BoardGroupAdminService groups, AttachmentLimits attachmentLimits,
                               BoardSkins skins, LatestSkins latestSkins, BoardWriteTextService writeTexts) {
        this.skins = skins;
        this.writeTexts = writeTexts;
        this.latestSkins = latestSkins;
        this.boards = boards;
        this.groups = groups;
        this.attachmentLimits = attachmentLimits;
    }

    @GetMapping(value = "/admin/boards", produces = MediaType.TEXT_HTML_VALUE)
    public String boards(Model model) {
        model.addAttribute("boards", boards.findAll());
        model.addAttribute("boardsWithPosts", boards.withPosts());
        var all = groups.findAll();
        model.addAttribute("groups", all);
        model.addAttribute("openGroups", all.stream().filter(BoardGroupAdminView::active).map(BoardGroupAdminView::id).toList());
        model.addAttribute("fileLimitMb", attachmentLimits.serverMaxMb());
        model.addAttribute("fileLimitTop", BoardRequest.MAX_FILE_MB);
        model.addAttribute("fileLimitKey", AttachmentLimits.FILE_KEY);
        model.addAttribute("skins", skins.all());
        model.addAttribute("skinsWithOptions", skins.withOptions());
        model.addAttribute("latestSkins", latestSkins.all());
        model.addAttribute("editor", writeTexts.editor());
        return "admin/boards";
    }
}
