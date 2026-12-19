package com.javaboard.dto.member;

import com.javaboard.dto.common.PlainText;
import com.javaboard.service.board.WithinContentLimit;
import com.javaboard.service.member.MemberSignatureLimit;
import com.javaboard.service.wordfilter.NoBannedWords;

/**
 * The signature form on the member page: plain text shown under each of the member's posts (addresses become links),
 * its length a site setting. Empty text is allowed (nothing is shown).
 */
public class SignatureForm {

    @WithinContentLimit(limit = MemberSignatureLimit.class)
    @PlainText(multiline = true, message = "서명에 입력할 수 없는 문자(제어 문자)가 들어 있습니다.")
    @NoBannedWords
    private String signature = "";

    public SignatureForm() {
    }

    public SignatureForm(String signature) {
        this.signature = signature;
    }

    public String getSignature() { return signature; }
    public void setSignature(String signature) { this.signature = signature == null ? "" : signature.strip(); }
}
