package com.javaboard.dto.collection;

import com.javaboard.domain.collection.SiteCollection;
import com.javaboard.dto.common.PlainText;
import com.javaboard.service.wordfilter.NoBannedWords;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * A site collection's title and its one line of introduction (may be empty). {@code shown} is the mark of what the box
 * "제목과 스타일" was opened with ({@link com.javaboard.dto.common.ShownValues}).
 */
public class SiteCollectionNameForm {

    @NotBlank(message = "제목을 입력하세요.")
    @Size(max = SiteCollection.TITLE_LENGTH, message = "제목은 {max}자까지 쓸 수 있습니다.")
    @PlainText(message = "제목에 입력할 수 없는 문자(제어 문자)가 들어 있습니다.")
    @NoBannedWords
    private String title = "";

    @Size(max = SiteCollection.INTRO_LENGTH, message = "소개는 {max}자까지 쓸 수 있습니다.")
    @PlainText(message = "소개에 입력할 수 없는 문자(제어 문자)가 들어 있습니다.")
    @NoBannedWords
    private String intro = "";

    private String shown;

    public SiteCollectionNameForm() {
    }

    public SiteCollectionNameForm(String title, String intro) {
        setTitle(title);
        setIntro(intro);
    }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title == null ? "" : title.strip(); }
    public String getIntro() { return intro; }
    public void setIntro(String intro) { this.intro = intro == null ? "" : intro.strip(); }
    public String getShown() { return shown; }
    public void setShown(String shown) { this.shown = shown; }
}
