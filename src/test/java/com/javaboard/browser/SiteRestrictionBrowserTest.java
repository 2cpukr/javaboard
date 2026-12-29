package com.javaboard.browser;

import com.javaboard.domain.board.Article;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.service.restriction.SiteRestrictions;
import com.javaboard.support.BrowserTest;
import com.microsoft.playwright.Browser;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/** 이용 제한 as a super administrator saves it, and what a visitor then sees on a computer and a phone. */
@BrowserTest
class SiteRestrictionBrowserTest extends AdminBrowserTestSupport {

    private static final String NOTICE = "새 사이트로 옮기는 중입니다. 글은 계속 읽을 수 있습니다.";

    @Autowired
    private BoardRepository boards;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private long post;

    @BeforeAll
    void seedAPostForVisitors() {
        boardForVisitors("browser_restricted", "이용 제한 게시판");
        var writer = members().member("browser-rst-writer", PASSWORD, "제한화면글쓴이");
        post = transactionTemplate.execute(status -> {
            var article = Article.post(boards.findByCode("browser_restricted").orElseThrow(), writer, "막은 동안 읽는 글", "본문", false);
            entityManager.persist(article);
            article.startThread();
            return article.getId();
        });
    }

    /** The bar stands clear of what is over it: the header, or a phone's row of board names. */
    private void theBarStandsClear() {
        assertThat((Boolean) page.evaluate("""
                () => {
                    const top = Math.max(...[...document.querySelectorAll("#site-top > *")].map((box) => box.getBoundingClientRect().bottom), 0);
                    return document.querySelector("#read-only-bar p").getBoundingClientRect().top - top >= 8;
                }""")).isTrue();
    }

    @AfterEach
    void open() {
        siteSettings().restore();
    }

    private void visit(int width, String path) {
        context.close();
        openPage(new Browser.NewContextOptions().setViewportSize(width, 800));
        page.navigate(path);
    }

    @Test
    void whatIsClosedIsSavedAndVisitorsAreToldWhy() {
        siteSettings().keep(SiteRestrictions.SIGNUP_CLOSED_KEY, SiteRestrictions.READ_ONLY_KEY, SiteRestrictions.SIGN_IN_CLOSED_KEY,
                SiteRestrictions.NOTICE_KEY, SiteRestrictions.ENDS_AT_KEY, SiteRestrictions.OPENS_ITSELF_KEY);
        page.navigate("/admin/dashboard");
        openFromMenu("restrictions");
        page.waitForURL("**/admin/restrictions");
        var form = page.locator("#restrictions-form");
        assertThat(page.locator("#restrictions-on")).hasCount(0);
        form.locator("[name=readOnly]").check();
        form.locator("[name=opensItself]").check();
        form.locator("button[type=submit]").click();
        assertThat(form.locator("[role=alert]")).containsText("끝나는 때를 정하세요");

        form.locator("[name=signupClosed]").check();
        form.locator("[name=opensItself]").uncheck();
        form.locator("[name=notice]").fill(NOTICE);
        form.locator("[name=endsAt]").fill(LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).plusDays(5) + "T18:00");
        form.locator("button[type=submit]").click();
        assertThat(page.locator("#restrictions-on")).hasText("가입 중단, 읽기 전용 켜짐");
        assertThat(form.locator("[name=memberSignInClosed]")).not().isChecked();
        screenshot("restrictions-admin");

        for (int width : new int[]{1280, 390}) {
            visit(width, "/boards/browser_restricted");
            assertThat(page.locator("#read-only-bar")).containsText(NOTICE);
            assertThat(page.locator("#read-only-bar")).containsText("오후 6시까지 (예정)");
            theBarStandsClear();
            screenshot("restrictions-list-" + width);
            page.navigate("/boards/browser_restricted/" + post);
            theBarStandsClear();
            screenshot("restrictions-post-" + width);
            page.navigate("/register");
            assertThat(page.locator(".restriction-box")).containsText("지금은 회원가입을 받지 않습니다.");
            assertThat(page.locator("main form")).hasCount(0);
            screenshot("restrictions-register-" + width);
        }

        siteSettings().set(SiteRestrictions.SIGN_IN_CLOSED_KEY, true);
        page.navigate("/login");
        assertThat(page.locator(".restriction-box")).containsText("지금은 로그인할 수 없습니다.");
        assertThat(page.locator("#sign-in")).hasCount(0);
        screenshot("restrictions-login");
    }
}
