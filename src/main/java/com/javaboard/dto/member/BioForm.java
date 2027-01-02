package com.javaboard.dto.member;

import com.javaboard.dto.common.PlainText;
import com.javaboard.service.board.WithinContentLimit;
import com.javaboard.service.member.MemberBioLimit;
import com.javaboard.service.wordfilter.NoBannedWords;

/**
 * The profile form on the member page: plain text (addresses become links when shown) or what was written in the web editor, its length a site setting,
 * and whether others may see it. Empty text is allowed (nothing is shown).
 */
public class BioForm {

    @WithinContentLimit(limit = MemberBioLimit.class)
    @PlainText(multiline = true, message = "프로필에 입력할 수 없는 문자(제어 문자)가 들어 있습니다.")
    @NoBannedWords
    private String content = "";

    /** What the web editor holds (JSON) when the text was written there, {@code content} then being its words; else blank. */
    private String contentDoc;

    private boolean open;

    public BioForm() {
    }

    public BioForm(String content, String contentDoc, boolean open) {
        this.content = content;
        this.contentDoc = contentDoc;
        this.open = open;
    }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content == null ? "" : content.strip(); }
    public String getContentDoc() { return contentDoc; }
    public void setContentDoc(String contentDoc) { this.contentDoc = contentDoc; }
    /** Written in the web editor. */
    public boolean isRich() { return contentDoc != null && !contentDoc.isBlank(); }
    public boolean isOpen() { return open; }
    public void setOpen(boolean open) { this.open = open; }
}
