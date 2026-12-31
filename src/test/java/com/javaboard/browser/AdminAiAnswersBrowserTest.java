package com.javaboard.browser;

import com.javaboard.support.BrowserTest;
import com.microsoft.playwright.Route;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/** AI > "AI 답 보기" in headless Chromium: who sees it on a board, a try (its answer is a stand-in) and the limits. */
@BrowserTest
class AdminAiAnswersBrowserTest extends AdminBrowserTestSupport {

    @BeforeAll
    void aBoard() {
        boardForVisitors("aians_market", "답 시험 장터");
    }

    @Test
    void aBoardIsChosenTriedAndLimited() {
        openFromMenu("ai-answers");
        var audience = page.locator(".board-row:has-text('답 시험 장터') select");
        assertThat(audience).hasValue("OFF");
        audience.selectOption("ADMINS");
        page.locator("#settings-submit").click();
        expectNotice("쓸 게시판을 저장했습니다. 글은 1분마다 조금씩 준비합니다.");
        page.reload();
        assertThat(audience).hasValue("ADMINS");

        page.locator(".opt-tabs [data-tab=prompts]").click();
        assertThat(page.locator("#try-result")).isHidden();
        page.route("**/ai-answers/try", route -> route.fulfill(new Route.FulfillOptions().setContentType("application/json").setBody("""
                {"found":[{"number":1,"title":"시게이트 <b>8TB</b> 하드 2개","address":"/boards/aians_market/1","how":"낱말, 뜻","nearness":"0.71"},
                {"number":2,"title":"WD 레드 8테라 HDD 4개 일괄","address":"/boards/aians_market/2","how":"뜻","nearness":"0.66"}],
                "answers":[{"by":{"name":"OpenAI small (지금 모델)","took":"1.1초, 1,000번이면 약 0.6달러"},"sentences":[{"text":"두 개면 개당 13만 원입니다.","sources":[1]}],"problem":null},
                {"by":{"name":"OpenAI large","took":"2.6초"},"sentences":[],"problem":"답하지 않았습니다."}],"problem":null}""")));
        page.locator("#try-form select").selectOption(new com.microsoft.playwright.options.SelectOption().setLabel("답 시험 장터"));
        page.locator("#try-form input").fill("8TB 하드");
        page.locator("#try-form button[type=submit]").click();
        assertThat(page.locator("#try-found tbody tr")).hasCount(2);
        assertThat(page.locator("#try-found")).containsText("시게이트 <b>8TB</b> 하드 2개");
        assertThat(page.locator("#try-answers .try-answer").first()).containsText("OpenAI small (지금 모델)");
        assertThat(page.locator("#try-answers .try-answer").first()).containsText("두 개면 개당 13만 원입니다. 1");
        assertThat(page.locator("#try-answers .try-answer").nth(1)).containsText("답하지 않았습니다.");
        screenshot("admin-ai-answers");
        page.locator(".opt-tabs [data-tab=settings]").click();

        var limit = page.locator("input[name='ai_answer.member_daily_limit']");
        limit.fill("7");
        page.locator("#settings-submit").click();
        expectNotice("AI 답 보기 설정을 저장했습니다.");
        page.reload();
        assertThat(limit).hasValue("7");
        limit.fill("5");
        page.locator("#settings-submit").click();
        expectNotice("AI 답 보기 설정을 저장했습니다.");
        audience.selectOption("OFF");
        page.locator("#settings-submit").click();
        expectNotice("쓸 게시판을 저장했습니다. 글은 1분마다 조금씩 준비합니다.");
    }

    /** Without a key here, no model can be added: the window stays open with what was typed and says which key is missing. */
    @Test
    void aModelThatCannotBeAskedStaysInItsWindow() {
        openFromMenu("ai");
        page.locator("#open-create").click();
        page.locator("#model-form label:has-text('Claude')").click();
        page.locator("#model-name").fill("claude-sonnet-5-6");
        page.locator("#model-input").fill("2");
        page.locator("#model-output").fill("10");
        page.locator("#model-submit").click();
        assertThat(page.locator("#model-errors")).containsText("JAVABOARD_CLAUDE_API_KEY");
        assertThat(page.locator("#model-name")).hasValue("claude-sonnet-5-6");
    }
}
