package com.javaboard.dto.member;

import com.javaboard.dto.common.PlainText;
import com.javaboard.service.board.WithinContentLimit;
import com.javaboard.service.member.MemberBioLimit;
import com.javaboard.service.wordfilter.NoBannedWords;

/**
 * The profile form on the member page: plain text (addresses become links when shown), its length a site setting,
 * and whether others may see it. Empty text is allowed (nothing is shown).
 */
public class BioForm {

    @WithinContentLimit(limit = MemberBioLimit.class)
    @PlainText(multiline = true, message = "프로필에 입력할 수 없는 문자(제어 문자)가 들어 있습니다.")
    @NoBannedWords
    private String content = "";

    private boolean open;

    public BioForm() {
    }

    public BioForm(String content, boolean open) {
        this.content = content;
        this.open = open;
    }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content == null ? "" : content.strip(); }
    public boolean isOpen() { return open; }
    public void setOpen(boolean open) { this.open = open; }
}
