package com.javaboard.dto.member;

/**
 * Withdrawing from the member's page ({@code POST /my/withdraw}) or the app: the password confirms it; an account
 * without a password (SNS sign-up) needs the confirmation once more ({@code ReauthService}; the app sends its ticket).
 */
public class WithdrawForm {

    private String password;

    private String reauthTicket;

    public String getPassword() { return password; }
    public String getReauthTicket() { return reauthTicket; }

    public void setPassword(String password) { this.password = password; }
    public void setReauthTicket(String reauthTicket) { this.reauthTicket = reauthTicket; }

    @Override
    public String toString() {
        return "WithdrawForm[]";
    }
}
