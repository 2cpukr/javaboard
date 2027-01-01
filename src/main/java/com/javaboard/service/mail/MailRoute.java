package com.javaboard.service.mail;

/** One way a mail can go out now: the server and the password that signs in to it (kept out of {@link #toString}). */
record MailRoute(MailProvider provider, MailServer server, String password) {

    @Override
    public String toString() {
        return provider.label();
    }
}
