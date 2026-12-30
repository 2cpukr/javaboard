package com.javaboard.controller.minigame;

import com.javaboard.controller.FormErrors;
import com.javaboard.controller.board.AttachmentController;
import com.javaboard.controller.board.FileResponses;
import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.minigame.vote.DailyVoteForm;
import com.javaboard.dto.minigame.vote.DailyVotePage;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.SitePublicPages;
import com.javaboard.service.attachment.ThumbnailQueue;
import com.javaboard.service.minigame.vote.DailyVotePhotoDesk;
import com.javaboard.service.minigame.vote.DailyVotePhotos;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

/** The daily votes' photos: shown to who may see the vote, changed by administrators ({@link DailyVoteAdministrators}). */
@SitePage
public class DailyVotePhotoController implements SitePublicPages {

    private final DailyVotePhotos photos;
    private final DailyVotePhotoDesk desk;
    private final ThumbnailQueue thumbnails;
    private final DailyVoteAdministrators administrators;
    private final DailyVoteScreen screen;

    public DailyVotePhotoController(DailyVotePhotos photos, DailyVotePhotoDesk desk, ThumbnailQueue thumbnails,
                                    DailyVoteAdministrators administrators, DailyVoteScreen screen) {
        this.photos = photos;
        this.desk = desk;
        this.thumbnails = thumbnails;
        this.administrators = administrators;
        this.screen = screen;
    }

    @Override
    public List<String> paths() {
        return List.of("/games/vote/photos/*");
    }

    @GetMapping("/games/vote/photos/{id}")
    public ResponseEntity<Resource> photo(@PathVariable Long id, @RequestParam(required = false) String size, Authentication authentication,
                                          @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        thumbnails.await(DailyVotePhotos.THUMBNAILS, id);
        return FileResponses.shown(photos.send(id, AttachmentController.SMALL.equals(size), principal == null ? null : principal.getUserId(),
                administrators.are(authentication)));
    }

    /** The page with an administrator's form for the photos of a candidate, in its row. */
    @GetMapping("/games/vote/candidates/{id}/photos")
    public String candidateForm(@PathVariable Long id, DailyVoteBack at, Authentication authentication,
                                @AuthenticationPrincipal DatabaseUserPrincipal principal, Model model, RedirectAttributes redirect) {
        administrators.require(authentication);
        return screen.edit(new DailyVotePage.Editing(id, null, false), at, authentication, principal, model, redirect);
    }

    /** The same for the vote of now, under it. */
    @GetMapping("/games/vote/{id}/photos")
    public String voteForm(@PathVariable Long id, DailyVoteBack at, Authentication authentication,
                           @AuthenticationPrincipal DatabaseUserPrincipal principal, Model model, RedirectAttributes redirect) {
        administrators.require(authentication);
        return screen.edit(new DailyVotePage.Editing(null, id, false), at, authentication, principal, model, redirect);
    }

    @PostMapping("/games/vote/photos")
    public String edit(@RequestParam(required = false) Long candidate, @RequestParam(required = false) Long vote,
                       @ModelAttribute("form") DailyVoteForm form, BindingResult result, DailyVoteBack at, Authentication authentication,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Model model, RedirectAttributes redirect) {
        administrators.require(authentication);
        if (!result.hasErrors()) {
            try {
                if (candidate != null) {
                    desk.changeOfCandidate(principal.getUserId(), candidate, form.photos());
                } else {
                    desk.changeOfVote(principal.getUserId(), vote, form.photos());
                }
                return DailyVoteController.act(at, redirect, () -> "사진을 고쳤습니다.");
            } catch (BusinessException e) {
                if (e.getStatus() == HttpStatus.NOT_FOUND) {
                    throw e;
                }
                FormErrors.reject(result, e);
            }
        }
        return screen.edit(new DailyVotePage.Editing(candidate, vote, false), at, authentication, principal, model, redirect);
    }
}
