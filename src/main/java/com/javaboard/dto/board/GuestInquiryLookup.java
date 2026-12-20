package com.javaboard.dto.board;

/** The contact and password a visitor gave with their 상담 문의, to find it again (GuestInquiryMine). */
public class GuestInquiryLookup {

    private String contact;
    private String password;

    public String getContact() { return contact; }
    public void setContact(String contact) { this.contact = contact; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
}
