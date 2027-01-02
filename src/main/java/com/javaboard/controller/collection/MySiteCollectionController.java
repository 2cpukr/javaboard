package com.javaboard.controller.collection;

import com.javaboard.controller.member.MyInfoLine;
import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.collection.SiteCollectionSearch;
import com.javaboard.service.collection.site.SiteCollectionDesk;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Optional;

/**
 * 마이페이지 "모음": the 모음 관리자 change the site's 모음 together, signed in to the site as always. Nothing here names the
 * admin area; for a member who is none there is nothing here (404).
 */
@SitePage
@RequestMapping(MySiteCollectionController.PATH)
public class MySiteCollectionController extends SiteCollectionDeskController {

    static final String PATH = "/my/moum";
    private static final SiteCollectionDeskPlace PLACE = new SiteCollectionDeskPlace(PATH, "my/site-collection", true);

    private final SiteCollectionDeskPage page;

    public MySiteCollectionController(SiteCollectionDeskParts parts) {
        super(parts, PLACE);
        this.page = parts.page();
    }

    @GetMapping("/find")
    public String find(@ModelAttribute SiteCollectionSearch search, @RequestParam(defaultValue = "1") int page,
                       Authentication authentication, Model model) {
        return this.page.find(PLACE, search, page, authentication, model);
    }

    /** On the 내 정보 of its managers. */
    @Component
    @Order(60)
    static class Line implements MyInfoLine {

        private final SiteCollectionDesk desk;

        Line(SiteCollectionDesk desk) {
            this.desk = desk;
        }

        @Override
        public boolean profile() {
            return true;
        }

        @Override
        public Optional<MyInfoLine.Line> of(Long userId) {
            return desk.managing() ? Optional.of(new MyInfoLine.Line("my-site-collection-link", "모음",
                    desk.require().getCollection().isOpen() ? "열림" : "닫힘", PATH)) : Optional.empty();
        }
    }
}
