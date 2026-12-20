package com.javaboard.dto.board;

import jakarta.validation.constraints.AssertTrue;

/**
 * A 상담 문의 board's form: the post's title and text (checked as {@link ArticleForm}), the skin's name and contact
 * ({@code extras[name]}, {@code extras[contact]}, checked by the skin), the consent to collecting them and
 * {@code website}, a box people never see (a robot that fills it is answered as if it had been taken). Notices,
 * secret choice, files and the web editor document are not taken from it.
 */
public class GuestInquiryForm extends ArticleForm {

    @AssertTrue(message = "개인정보 수집·이용에 동의해야 문의할 수 있습니다.")
    private boolean agreeInquiry;

    private String website;

    /** A visitor's password to find, change or delete the question later (GuestInquiryMine); members have none. */
    private String password;

    public boolean isAgreeInquiry() { return agreeInquiry; }
    public void setAgreeInquiry(boolean agreeInquiry) { this.agreeInquiry = agreeInquiry; }
    public String getWebsite() { return website; }
    public void setWebsite(String website) { this.website = website; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
}
