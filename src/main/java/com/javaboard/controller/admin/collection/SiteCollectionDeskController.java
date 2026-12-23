package com.javaboard.controller.admin.collection;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.controller.board.BoardPages;
import com.javaboard.domain.collection.CollectionStyle;
import com.javaboard.domain.collection.PostCollectionImage;
import com.javaboard.dto.collection.CollectionFooterForm;
import com.javaboard.service.collection.theme.ImportedTheme;
import com.javaboard.dto.collection.SiteCollectionDressForm;
import com.javaboard.dto.collection.SiteCollectionNameForm;
import com.javaboard.dto.collection.SiteCollectionSearch;
import com.javaboard.dto.common.MoveDirection;
import com.javaboard.dto.editor.UploadedImage;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.collection.CollectionFooters;
import com.javaboard.service.collection.CollectionImages;
import com.javaboard.service.collection.site.SiteCollectionAdmin;
import com.javaboard.service.collection.site.SiteCollectionDesk;
import com.javaboard.service.collection.site.SiteCollectionPicks;
import com.javaboard.service.collection.site.SiteCollections;
import com.javaboard.service.collection.theme.ThemeImport;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.function.Supplier;

/**
 * "내 모음": the manager of a site collection picks its posts, dresses it and sees what authors took down. Which collection
 * someone may change is checked by {@link SiteCollectionDesk}: a manager only their own, a super administrator every one.
 * Every change goes back to its place on the screen with {@code saved} or {@code problem}.
 */
@AdminPage
@AdminMenu(value = SiteCollectionDesk.MENU, label = "내 모음", group = "게시판", order = 49,
        icon = "M2.25 12.75V12A2.25 2.25 0 0 1 4.5 9.75h15A2.25 2.25 0 0 1 21.75 12v.75m-8.69-6.44-2.12-2.12a1.5 1.5 0 0 0-1.061-.44H4.5A2.25 2.25 0 0 0 2.25 6v12a2.25 2.25 0 0 0 2.25 2.25h15A2.25 2.25 0 0 0 21.75 18V9a2.25 2.25 0 0 0-2.25-2.25h-5.379a1.5 1.5 0 0 1-1.06-.44Z")
@RequestMapping("/admin/" + SiteCollectionDesk.MENU)
public class SiteCollectionDeskController {

    private final SiteCollectionDeskPage page;
    private final SiteCollectionDesk desk;
    private final SiteCollectionPicks picks;
    private final CollectionImages images;
    private final CollectionFooters footers;
    private final ThemeImport themes;

    public SiteCollectionDeskController(SiteCollectionDeskPage page, SiteCollectionDesk desk, SiteCollectionPicks picks,
                                        CollectionImages images, CollectionFooters footers, ThemeImport themes) {
        this.page = page;
        this.desk = desk;
        this.picks = picks;
        this.images = images;
        this.footers = footers;
        this.themes = themes;
    }

    /** The administrator's own collection; a super administrator without one goes on to all of them. */
    @GetMapping
    public String mine(@RequestParam(defaultValue = "posts") String tab, Authentication authentication) {
        var mine = desk.mine();
        if (mine.isPresent()) {
            return "redirect:" + SiteCollectionDeskPage.base(mine.get().getId())
                    + ("requests".equals(tab) ? "/requests" : "look".equals(tab) ? "/look" : "");
        }
        return BoardAccess.topAdministrator(authentication) ? "redirect:/admin/" + SiteCollectionAdmin.MENU
                : "admin/my-collection-none";
    }

    @GetMapping("/{id:\\d+}")
    public String posts(@PathVariable Long id, @ModelAttribute SiteCollectionSearch search,
                        @RequestParam(defaultValue = "1") int page, Authentication authentication, Model model) {
        return this.page.posts(id, search, page, authentication, model);
    }

    @GetMapping("/{id:\\d+}/look")
    public String look(@PathVariable Long id, Model model) {
        return page.look(id, null, null, model);
    }

    @GetMapping("/{id:\\d+}/requests")
    public String requests(@PathVariable Long id, Model model) {
        return page.requests(id, model);
    }

    @PostMapping("/{id:\\d+}/open")
    public String open(@PathVariable Long id, @RequestParam boolean open, RedirectAttributes flash) {
        desk.open(id, open);
        return saved(flash, open ? "모음을 열었습니다." : "모음을 닫았습니다.", SiteCollectionDeskPage.base(id));
    }

    /** Puts a post in ({@code code}: its board's) and goes back to the same search. */
    @PostMapping("/{id:\\d+}/posts")
    public String add(@PathVariable Long id, @RequestParam String code, @RequestParam Long articleId,
                      @RequestParam(defaultValue = "false") boolean fromRequests, @ModelAttribute SiteCollectionSearch search,
                      @RequestParam(defaultValue = "1") int page, Authentication authentication, RedirectAttributes flash) {
        var back = fromRequests ? SiteCollectionDeskPage.base(id) + "/requests" : searched(id, search, page);
        try {
            picks.add(id, code, articleId, authentication);
        } catch (BusinessException e) {
            flash.addFlashAttribute("problem", e.getMessage());
            return "redirect:" + back;
        }
        return saved(flash, "모음에 넣었습니다.", back);
    }

    @PostMapping("/{id:\\d+}/posts/{articleId}/delete")
    public String remove(@PathVariable Long id, @PathVariable Long articleId, @ModelAttribute SiteCollectionSearch search,
                         @RequestParam(defaultValue = "1") int page, RedirectAttributes flash) {
        picks.remove(id, articleId);
        return saved(flash, "모음에서 뺐습니다. 게시판의 글은 그대로 있습니다.", searched(id, search, page));
    }

    /** {@code to}: TOP, UP or DOWN. */
    @PostMapping("/{id:\\d+}/posts/{articleId}/move")
    public String move(@PathVariable Long id, @PathVariable Long articleId, @RequestParam Place to,
                       @ModelAttribute SiteCollectionSearch search, @RequestParam(defaultValue = "1") int page) {
        switch (to) {
            case TOP -> picks.moveToTop(id, articleId);
            case UP -> picks.move(id, articleId, MoveDirection.UP);
            case DOWN -> picks.move(id, articleId, MoveDirection.DOWN);
        }
        return "redirect:" + searched(id, search, page) + "#post-" + articleId;
    }

    /** Where a post may be moved to. */
    public enum Place { TOP, UP, DOWN }

    private static String searched(Long id, SiteCollectionSearch search, int page) {
        return search.at(SiteCollectionDeskPage.base(id)) + (page > 1 ? "&page=" + page : "");
    }

    @PostMapping("/{id:\\d+}/dress")
    public String dress(@PathVariable Long id, @Valid @ModelAttribute("nameForm") SiteCollectionNameForm name, BindingResult errors,
                        @RequestParam CollectionStyle style, @RequestParam(defaultValue = "") String theme, Model model,
                        RedirectAttributes flash) {
        if (errors.hasErrors()) {
            model.addAttribute("nameProblem", errors.getAllErrors().getFirst().getDefaultMessage());
            return page.look(id, name, null, model);
        }
        desk.dress(id, new SiteCollectionDressForm(name, style, theme));
        return saved(flash, "저장했습니다.", SiteCollectionDeskPage.base(id) + "/look");
    }

    /** The colours of a theme's address, shown to choose from; nothing is saved yet. */
    @PostMapping("/{id:\\d+}/theme/address")
    public String themeAddress(@PathVariable Long id, @RequestParam(defaultValue = "") String url, RedirectAttributes flash) {
        flash.addFlashAttribute("themeUrl", url);
        return imported(id, flash, () -> themes.fromAddress(url));
    }

    @PostMapping("/{id:\\d+}/theme/code")
    public String themeCode(@PathVariable Long id, @RequestParam(defaultValue = "") String code, RedirectAttributes flash) {
        flash.addFlashAttribute("codeOpen", true);
        return imported(id, flash, () -> themes.fromCode(code));
    }

    private String imported(Long id, RedirectAttributes flash, Supplier<ImportedTheme> theme) {
        desk.require(id);
        try {
            flash.addFlashAttribute("imported", theme.get());
        } catch (BusinessException e) {
            flash.addFlashAttribute("themeProblem", e.getMessage());
            flash.addFlashAttribute("codeOpen", true);
        }
        return "redirect:" + SiteCollectionDeskPage.base(id) + "/look#theme-import";
    }

    @PostMapping("/{id:\\d+}/theme/colors")
    public String themeColors(@PathVariable Long id, @RequestParam(defaultValue = "") String colors, RedirectAttributes flash) {
        desk.changeColors(id, colors);
        return saved(flash, "가져온 테마 색을 저장했습니다.", SiteCollectionDeskPage.base(id) + "/look");
    }

    @PostMapping("/{id:\\d+}/pictures/banner")
    public String banner(@PathVariable Long id, @RequestParam(required = false) MultipartFile file,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, RedirectAttributes flash) {
        try {
            images.replace(desk.of(id), BoardPages.userId(principal), PostCollectionImage.Kind.BANNER, file);
        } catch (BusinessException e) {
            if (!"file".equals(e.getField())) {
                throw e;
            }
            flash.addFlashAttribute("pictureProblem", e.getMessage());
            return "redirect:" + SiteCollectionDeskPage.base(id) + "/look#banner";
        }
        return saved(flash, "배너를 바꿨습니다.", SiteCollectionDeskPage.base(id) + "/look#banner");
    }

    @PostMapping("/{id:\\d+}/pictures/banner/delete")
    public String removeBanner(@PathVariable Long id, RedirectAttributes flash) {
        images.remove(desk.of(id), PostCollectionImage.Kind.BANNER);
        return saved(flash, "배너를 뺐습니다.", SiteCollectionDeskPage.base(id) + "/look#banner");
    }

    /** Saves the footer; a refused one stays in the editor with the reason. */
    @PostMapping("/{id:\\d+}/footer")
    public String footer(@PathVariable Long id, @ModelAttribute CollectionFooterForm form, Model model, RedirectAttributes flash) {
        try {
            footers.save(desk.of(id), form);
        } catch (BusinessException e) {
            if (!"content".equals(e.getField())) {
                throw e;
            }
            model.addAttribute("footerProblem", e.getMessage());
            return page.look(id, null, form, model);
        }
        return saved(flash, "꼬리말을 저장했습니다.", SiteCollectionDeskPage.base(id) + "/look#footer");
    }

    @PostMapping("/{id:\\d+}/footer/images")
    @ResponseBody
    public UploadedImage footerImage(@PathVariable Long id, @RequestParam(name = "file", required = false) MultipartFile file,
                                     @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        return images.uploadForFooter(desk.of(id), BoardPages.userId(principal), file);
    }

    private static String saved(RedirectAttributes flash, String message, String back) {
        flash.addFlashAttribute("saved", message);
        return "redirect:" + back;
    }
}
