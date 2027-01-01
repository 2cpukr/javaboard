package com.javaboard.browser;

import com.javaboard.domain.board.BoardAttachments;
import com.javaboard.domain.board.ImagePosition;
import com.javaboard.support.BrowserTest;
import com.javaboard.support.TestPictures;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.FilePayload;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/**
 * Files put into a post's form without its button: dropped on the page from the desktop, or pasted, as a screen capture is.
 * On the web editor's text a picture goes into the text. A photo over the board's size is made smaller, and the post waits
 * for it.
 */
@BrowserTest
class PostFormFilesBrowserTest extends EditorBrowserTestSupport {

    private static final int MAX_KB = 1000;

    @TempDir
    private Path desktop;

    @BeforeAll
    void seed() {
        members().member("browser-dropper", PASSWORD, "끌어놓는이");
        var files = new BoardAttachments(true, 4, MAX_KB, "", false, ImagePosition.TOP, 800, false);
        board("bpf_text", false, files, null);
        board("bpf_rich", true, files, null);
    }

    private void write(String board, String title) {
        open("desktop", "browser-dropper");
        page.navigate("/boards/" + board + "/write");
        page.locator("#title").fill(title);
    }

    private Path file(String name, byte[] content) throws Exception {
        return Files.write(desktop.resolve(name), content);
    }

    private Locator body() {
        return page.locator("#article-body");
    }

    private Locator count() {
        return page.locator(".attachment-count");
    }

    @Test
    void filesDroppedAnywhereOnThePageAreTaken() throws Exception {
        write("bpf_text", "그래픽카드 팝니다");
        var photo = file("card.png", TestPictures.png(60, 40));
        var receipt = file("receipt.pdf", new byte[]{1});
        var both = new DraggedFiles(page, photo, receipt);
        both.holdOver(body());
        var box = page.locator(".text-box");
        // The page says that it takes them.
        assertThat(box).hasCSS("outline-style", "dashed");
        screenshot("post-form-files-held");
        both.leave();
        assertThat(box).hasCSS("outline-style", "none");

        both.dropOn(body());
        assertThat(count()).hasText("2/4");
        assertThat(box).hasCSS("outline-style", "none");
        new DraggedFiles(page, file("back.png", TestPictures.png(40, 60))).dropOn(page.locator("header").first());
        assertThat(count()).hasText("3/4");
        org.assertj.core.api.Assertions.assertThat(context.pages()).as("the browser opened none of them").hasSize(1);
        org.assertj.core.api.Assertions.assertThat(page.url()).endsWith("/boards/bpf_text/write");

        // What cannot be taken is told, and the rest is.
        new DraggedFiles(page, Files.createDirectory(desktop.resolve("photos")), photo, receipt).dropOn(body());
        assertThat(count()).hasText("4/4");
        assertThat(page.locator(".attachment-notice")).hasText(
                "photos: 폴더는 첨부할 수 없습니다. receipt.pdf: 파일은 4개까지 첨부할 수 있습니다. 이 파일은 첨부하지 않았습니다.");

        body().fill("상태 좋습니다.");
        submit().click();
        page.waitForURL(Pattern.compile("/boards/bpf_text/\\d+$"));
        assertThat(page.locator(".attachment-images img")).hasCount(3);
        assertThat(page.locator(".attachment-file").filter(new Locator.FilterOptions().setHasText("receipt.pdf"))).hasCount(1);
    }

    @Test
    void aCopiedPictureIsTakenAndCopiedWordsStayWords() {
        write("bpf_text", "점수 화면");
        Clipboard.paste(body(), TestPictures.png(60, 40));
        assertThat(count()).hasText("1/4");
        assertThat(page.locator(".attachment-photo img.attachment-thumb")).hasCount(1);
        // Cells of a spreadsheet, of which it gives a picture as well.
        Clipboard.paste(body(), "온도\t62", "", TestPictures.png(60, 40));
        assertThat(count()).hasText("1/4");
    }

    @Test
    void onTheWebEditorAPictureDroppedOnTheTextGoesIntoIt() throws Exception {
        write("bpf_rich", "조립기");
        var photo = file("case.png", TestPictures.png(60, 40));
        new DraggedFiles(page, photo).dropOn(text());
        assertThat(photo(0)).isVisible();
        assertThat(count()).hasText("0/4");

        // A drawing program's file has no place in the text, and the title none for a picture.
        new DraggedFiles(page, file("drawing.pdf", new byte[]{1})).dropOn(text());
        assertThat(count()).hasText("1/4");
        new DraggedFiles(page, photo).dropOn(page.locator("#title"));
        assertThat(count()).hasText("2/4");
        assertThat(text().locator("img.rich-image")).hasCount(1);
        assertThat(notice()).isHidden();
    }

    /** Such as a picture of the page, which Chrome holds like a file. */
    @Test
    void whatIsDraggedWithinThePageIsNoFile() throws Exception {
        write("bpf_text", "순서 바꾸기");
        page.locator("#article-files").setInputFiles(new FilePayload("보드.png", "image/png", TestPictures.png(60, 40)));
        var thumb = page.locator(".attachment-photo img.attachment-thumb");
        assertThat(thumb).isVisible();
        // By its left half; the buttons lie on the right one.
        thumb.dragTo(body(), new Locator.DragToOptions().setSourcePosition(10, 30));
        assertThat(body()).hasValue("");
        // The test's mouse holds no files. A drag ends by dropping, or with Esc; the next files are taken again.
        var back = file("back.png", TestPictures.png(40, 60));
        var ends = List.of("drop", "dragend");
        for (int i = 0; i < ends.size(); i++) {
            var taken = thumb.first().evaluate("""
                    (thumb, end) => {
                        const held = new DataTransfer();
                        held.items.add(new File([new Uint8Array(8)], "image.png", { type: "image/png" }));
                        const send = (type, place) => place.dispatchEvent(new DragEvent(type,
                            { dataTransfer: held, bubbles: true, cancelable: true }));
                        const text = document.getElementById("article-body");
                        send("dragstart", thumb);
                        const taken = !send("dragover", text);
                        send(end, end === "drop" ? text : thumb);
                        return taken;
                    }""", ends.get(i));
            org.assertj.core.api.Assertions.assertThat(taken).isEqualTo(false);
            assertThat(count()).hasText(i + 1 + "/4");
            new DraggedFiles(page, back).dropOn(body());
            assertThat(count()).hasText(i + 2 + "/4");
        }
    }

    @Test
    void aPhotoOverTheBoardsSizeIsMadeSmallerAndThePostWaitsForIt() {
        write("bpf_text", "큰 사진");
        body().fill("카메라로 찍었습니다.");
        // A slow computer: the photo is made smaller only when the test says so.
        page.evaluate("""
                () => {
                    const shrink = window.javaboardShrinkPhoto;
                    window.javaboardShrinkPhoto = (...photo) => new Promise((go) => { window.goOn = go; }).then(() => shrink(...photo));
                }""");
        var large = TestPictures.noise(700, 600);
        org.assertj.core.api.Assertions.assertThat(large.length).as("over the board's size").isGreaterThan(MAX_KB * 1024);
        page.locator("#article-files").setInputFiles(new FilePayload("DSC_0412.png", "image/png", large));
        assertThat(count()).hasText("1/4");
        submit().click();
        assertThat(submit()).hasText("올리는 중…");
        page.waitForTimeout(300);
        org.assertj.core.api.Assertions.assertThat(page.url()).as("not sent yet").endsWith("/write");
        page.evaluate("goOn()");
        page.waitForURL(Pattern.compile("/boards/bpf_text/\\d+$"));
        assertThat(page.locator(".attachment-images img")).hasCount(1);
        assertThat(page.locator(".attachment-images img")).hasAttribute("alt", "DSC_0412.jpg");
    }

    @Test
    void aLargeFileThatCannotBeMadeSmallerIsLeftOutAndThatIsTold() {
        write("bpf_text", "큰 파일");
        var files = page.locator("#article-files");
        var notice = page.locator(".attachment-notice");
        // It would stop moving.
        files.setInputFiles(new FilePayload("움짤.gif", "image/gif", new byte[MAX_KB * 1024 + 1]));
        assertThat(notice).hasText("움짤.gif: 파일은 1000KB까지 첨부할 수 있습니다. 이 파일은 첨부하지 않았습니다.");
        assertThat(page.locator(".site-toast")).hasText("움짤.gif: 파일은 1000KB까지 첨부할 수 있습니다. 이 파일은 첨부하지 않았습니다.");
        assertThat(count()).hasText("0/4");
        // No picture, whatever its name says; only trying shows it.
        files.setInputFiles(new FilePayload("깨진 사진.jpg", "image/jpeg", new byte[MAX_KB * 1024 + 1]));
        assertThat(notice).hasText("깨진 사진.jpg: 파일은 1000KB까지 첨부할 수 있습니다. 이 파일은 첨부하지 않았습니다.");
        assertThat(count()).hasText("0/4");
        assertThat(page.locator(".attachment-new")).hasCount(0);
    }
}
