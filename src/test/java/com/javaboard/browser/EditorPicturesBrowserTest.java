package com.javaboard.browser;

import com.javaboard.support.BrowserTest;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Mouse;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.FilePayload;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Map;
import java.util.Random;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Pictures in the web editor, as someone who reviews things puts them in: several at once stand in the order they were
 * chosen in, whichever arrives first, the writer goes on below them meanwhile and the post waits for them; writing at a
 * selected picture goes on below it; it is moved, deleted and
 * made smaller with the tools of its row, or by its corners, and stands where the alignment buttons put it; one that is too large is made
 * smaller; and what is not taken is told under the tools, without a box to close.
 */
@BrowserTest
class EditorPicturesBrowserTest extends EditorBrowserTestSupport {

    private static final String BOARD = "bpi_board";

    @BeforeAll
    void seed() {
        members().members(PASSWORD, Map.of("browser-pictures-mobile", "사진폰", "browser-pictures-desktop", "사진컴"));
        board(BOARD, 300, false);
    }

    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void severalStandInTheOrderChosenAndThePostWaitsForThem(String screen) throws Exception {
        open(screen, "browser-pictures-" + screen);
        startPost(BOARD, "쿨러 사용기");
        page.keyboard().insertText("상자부터 봅니다.");
        var onTheirWay = new ArrayList<Route>();
        page.route("**/boards/" + BOARD + "/images", onTheirWay::add);
        choose(pictures(40, 50, 60, 70));
        assertThat(page.locator(".rich-arriving-one")).hasCount(4);
        page.waitForCondition(() -> onTheirWay.size() == 3);
        page.keyboard().insertText("사진 아래에 이어 쓴 글");
        screenshot(screen + "-editor-pictures-arriving");
        expectNoSidewaysScroll(screen + "-editor-pictures-arriving");

        var label = submit().textContent();
        submit().click();
        assertThat(submit()).hasText("사진 올리는 중…");
        assertThat(submit()).isDisabled();
        arrives(onTheirWay.get(2));
        page.waitForCondition(() -> onTheirWay.size() == 4);
        arrives(onTheirWay.get(3));
        arrives(onTheirWay.get(1));
        assertThat(photo(0)).hasCount(0);
        assertThat(page.locator(".rich-arriving-one")).hasCount(4);
        assertThat(submit()).isDisabled();
        onTheirWay.get(0).resume();
        // Nobody pressed again.
        expectLines(post(BOARD), "상자부터 봅니다.", "사진 40", "사진 50", "사진 60", "사진 70", "사진 아래에 이어 쓴 글");
        org.assertj.core.api.Assertions.assertThat(label.strip()).isEqualTo("등록하기");
    }

    private void arrives(Route picture) {
        page.waitForResponse(answer -> answer.request().equals(picture.request()), picture::resume);
    }

    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void writingAtAPictureGoesOnBelowItAndItsToolsMoveIt(String screen) throws Exception {
        open(screen, "browser-pictures-" + screen);
        startPost(BOARD, "케이스 사용기");
        page.keyboard().insertText("앞면");
        choose(pictures(40, 50));
        expectLines(text(), "앞면", "사진 40", "사진 50", "");
        var keyboard = new ComposingKeyboard(page);
        keyboard.type("ㄷ", "뒤", "뒷");
        expectLines(text(), "앞면", "사진 40", "사진 50", "뒷");
        photo(0).click();
        keyboard.type("ㅇ", "여", "옆");
        expectLines(text(), "앞면", "사진 40", "옆", "사진 50", "뒷");

        var tools = page.locator(".rich-table-tools[aria-label='사진']");
        assertThat(tools).isHidden();
        photo(1).click();
        assertThat(tools).isVisible();
        screenshot(screen + "-editor-picture-tools");
        expectNoSidewaysScroll(screen + "-editor-picture-tools");
        var up = tools.locator("button[aria-label='사진을 위로 옮기기']");
        var down = tools.locator("button[aria-label='사진을 아래로 옮기기']");
        up.click();
        expectLines(text(), "앞면", "사진 40", "사진 50", "옆", "뒷");
        up.click();
        up.click();
        expectLines(text(), "사진 50", "앞면", "사진 40", "옆", "뒷");
        assertThat(up).isDisabled();
        for (int step = 0; step < 4; step++) {
            down.click();
        }
        // At the end the editor keeps a line to go on in.
        expectLines(text(), "앞면", "사진 40", "옆", "뒷", "사진 50", "");
        assertThat(down).isDisabled();
        tools.locator("button[aria-label='사진 지우기']").click();
        expectLines(text(), "앞면", "사진 40", "옆", "뒷", "");
        assertThat(tools).isHidden();
        page.locator(".rich-toolbar button[aria-label='실행 취소']").click();
        assertThat(text().locator("img.rich-image")).hasCount(2);
    }

    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void aPictureIsMadeSmallerWithTheButtonsOrByItsCorners(String screen) throws Exception {
        open(screen, "browser-pictures-" + screen);
        startPost(BOARD, "크기를 고른 사진");
        // As wide as the text, and a small one.
        choose(pictures(800, 50));
        expectLines(text(), "사진 800", "사진 50", "");
        assertThat(page.locator(".rich-corners")).isHidden();
        photo(0).click();
        var tools = page.locator(".rich-photo-tools");
        double whole = shownWidth(0);
        press(tools, "작게");
        expectWidth(0, whole * 0.4);
        press(tools, "꽉 차게");
        expectWidth(0, whole);
        press(tools, "중간");
        expectWidth(0, whole * 0.7);
        screenshot(screen + "-editor-picture-size");
        expectNoSidewaysScroll(screen + "-editor-picture-size");
        assertThat(tools.locator("button").last()).isInViewport();

        dragCorner("left", "bottom", whole * 0.2);
        expectWidth(0, whole * 0.5);
        assertThat(tools.locator("button[aria-pressed=true]")).hasCount(0);
        dragCorner("right", "top", -whole);
        expectWidth(0, whole * 0.2);
        // One drag is one step back.
        page.locator(".rich-toolbar button[aria-label='실행 취소']").click();
        expectWidth(0, whole * 0.5);

        // It is never larger than it is.
        photo(1).click();
        dragCorner("right", "bottom", whole);
        expectWidth(1, 50);

        double share = ((Number) sent(BOARD).evaluate("text => { const style = getComputedStyle(text);"
                + " return text.querySelector('img.rich-size-50').getBoundingClientRect().width"
                + " / (text.clientWidth - parseFloat(style.paddingLeft) - parseFloat(style.paddingRight)); }")).doubleValue();
        org.assertj.core.api.Assertions.assertThat(share).isCloseTo(0.5, within(0.01));
        page.navigate(page.url() + "/edit");
        photo(0).click();
        expectWidth(0, whole * 0.5);
    }

    @ParameterizedTest
    @ValueSource(strings = {"mobile", "desktop"})
    void aPictureStandsWhereTheAlignmentButtonsPutIt(String screen) throws Exception {
        open(screen, "browser-pictures-" + screen);
        startPost(BOARD, "가운데에 놓은 사진");
        choose(pictures(800, 50));
        expectLines(text(), "사진 800", "사진 50", "");
        photo(0).click();
        double whole = shownWidth(0);
        press(page.locator(".rich-photo-tools"), "작게");
        expectPlace(0, 0);
        var center = align("가운데 정렬");
        center.click();
        assertThat(center).hasAttribute("aria-pressed", "true");
        // It stays selected: its corners go along.
        expectWidth(0, whole * 0.4);
        expectPlace(0, 0.5);
        screenshot(screen + "-editor-picture-center");
        align("오른쪽 정렬").click();
        expectPlace(0, 1);
        align("왼쪽 정렬").click();
        expectPlace(0, 0);
        page.locator(".rich-toolbar button[aria-label='실행 취소']").click();
        expectPlace(0, 1);

        // In the middle it grows to both sides, so the corner stays under the pointer.
        center.click();
        dragCorner("right", "bottom", whole * 0.1);
        expectWidth(0, whole * 0.6);
        expectPlace(0, 0.5);
        photo(1).click();
        align("오른쪽 정렬").click();
        expectPlace(1, 1);

        var post = sent(BOARD);
        org.assertj.core.api.Assertions.assertThat(place(post.locator("img").first())).isCloseTo(0.5, within(0.01));
        org.assertj.core.api.Assertions.assertThat(place(post.locator("img").last())).isCloseTo(1, within(0.01));
        screenshot(screen + "-post-picture-center");
        page.navigate(page.url() + "/edit");
        photo(0).click();
        assertThat(center).hasAttribute("aria-pressed", "true");
        expectPlace(0, 0.5);
    }

    private Locator align(String name) {
        return page.locator(".rich-toolbar button[aria-label='" + name + "']");
    }

    private void expectPlace(int number, double place) {
        org.assertj.core.api.Assertions.assertThat(place(photo(number))).isCloseTo(place, within(0.01));
    }

    /** Where the picture stands in the text's width: 0 at the left, 0.5 in the middle, 1 at the right. */
    private static double place(Locator picture) {
        return ((Number) picture.evaluate("picture => { const text = picture.closest('.rich-content');"
                + " const style = getComputedStyle(text), box = text.getBoundingClientRect(), own = picture.getBoundingClientRect();"
                + " const left = own.left - box.left - text.clientLeft - parseFloat(style.paddingLeft);"
                + " const free = text.clientWidth - parseFloat(style.paddingLeft) - parseFloat(style.paddingRight) - own.width;"
                + " return left / free; }")).doubleValue();
    }

    private static void press(Locator tools, String size) {
        var button = tools.locator("button", new Locator.LocatorOptions().setHasText(size));
        button.click();
        assertThat(button).hasAttribute("aria-pressed", "true");
    }

    /** Drags a corner of the selected picture sideways by so many pixels. */
    private void dragCorner(String side, String edge, double by) {
        var corner = page.locator(".rich-corner-" + side + ".rich-corner-" + edge);
        corner.scrollIntoViewIfNeeded();
        var box = corner.boundingBox();
        double x = box.x + box.width / 2;
        double y = box.y + box.height / 2;
        page.mouse().move(x, y);
        page.mouse().down();
        page.mouse().move(x + by, y, new Mouse.MoveOptions().setSteps(4));
        assertThat(page.locator(".rich-corners-size")).isVisible();
        page.mouse().up();
        assertThat(page.locator(".rich-corners-size")).isHidden();
    }

    private double shownWidth(int number) {
        return photo(number).boundingBox().width;
    }

    /** The selected picture is this wide, and its corners stand at it. */
    private void expectWidth(int number, double width) {
        org.assertj.core.api.Assertions.assertThat(shownWidth(number)).isCloseTo(width, within(1.5));
        org.assertj.core.api.Assertions.assertThat(page.locator(".rich-corners").boundingBox().width).isCloseTo(width, within(1.5));
    }

    @Test
    void oneTooLargeIsMadeSmallerAndWhatIsNotTakenIsTold() throws Exception {
        open("desktop", "browser-pictures-desktop");
        startPost(BOARD, "카메라 사용기");
        var photo = noise(500, 400);
        org.assertj.core.api.Assertions.assertThat(Files.size(photo)).as("over the board's 300KB").isGreaterThan(400 * 1024);
        choose(photo);
        expectLines(text(), "사진 500", "");
        assertThat(notice()).isHidden();

        // A GIF would stop moving.
        page.locator(".rich-editor input[type=file]").setInputFiles(
                new FilePayload("움직이는 그림.gif", "image/gif", new byte[400 * 1024]));
        assertThat(notice()).hasText("움직이는 그림.gif: 이미지는 300KB까지 넣을 수 있습니다.");
        expectLines(text(), "사진 500", "");
    }

    /** A picture no compression makes much smaller. */
    private static Path noise(int width, int height) throws Exception {
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var random = new Random(1);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                image.setRGB(x, y, random.nextInt());
            }
        }
        var file = Files.createTempFile("editor-photo", ".png");
        ImageIO.write(image, "png", file.toFile());
        return file;
    }

    @Test
    void anEndedSignInIsToldWithWhatToDo() throws Exception {
        open("desktop", "browser-pictures-desktop");
        page.clock().install();
        startPost(BOARD, "오래 쓴 글");
        page.keyboard().insertText("한 시간째 쓰는 글");
        var boxes = new ArrayList<String>();
        page.onDialog(box -> boxes.add(box.message()));
        context.clearCookies();
        expectStatus(403);
        choose(pictures(40, 50));
        assertThat(notice()).hasText("로그인이 풀려 사진을 올리지 못했습니다. 등록하기를 누르면 로그인한 뒤 쓰던 글로 돌아옵니다.");
        assertThat(notice()).isInViewport();
        org.assertj.core.api.Assertions.assertThat(boxes).isEmpty();
        expectLines(text(), "한 시간째 쓰는 글", "");
        screenshot("desktop-editor-signed-out");

        // It stays long enough to be read, and goes once the writer has gone on.
        page.keyboard().insertText(" 더");
        assertThat(notice()).isVisible();
        page.clock().fastForward(11_000);
        assertThat(notice()).isVisible();
        page.keyboard().insertText(" 씁니다");
        assertThat(notice()).isHidden();
    }
}
