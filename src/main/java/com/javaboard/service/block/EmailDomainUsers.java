package com.javaboard.service.block;

/** Tells how many use an email of a domain before it is blocked; the member module answers. */
public interface EmailDomainUsers {

    /** Those with an email of the domain or of one below it. */
    long count(EmailDomain domain);
}
