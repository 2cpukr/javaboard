package com.javaboard.service.member;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.naming.Context;
import javax.naming.NameNotFoundException;
import javax.naming.NamingException;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;
import java.util.Hashtable;

/**
 * Asks the DNS whether a domain takes mail: it has a mail server (MX), or without one an address (A, AAAA) that mail
 * goes to instead (RFC 5321 5.1). A domain that says it takes no mail (MX ".", RFC 7505) does not. Only the domain is
 * asked about, never the address. When the DNS does not answer in time or answers with an error, nothing is known.
 */
@Component
class MailDomainLookup {

    enum Answer { TAKES_MAIL, NO_MAIL, UNKNOWN }

    private static final Logger log = LoggerFactory.getLogger(MailDomainLookup.class);

    private final Hashtable<String, String> environment = new Hashtable<>();

    /** {@code server}: {@code dns:} for the name servers of the machine, or {@code dns://host:port}. */
    MailDomainLookup(@Value("${javaboard.email-domain-check.server:dns:}") String server,
                     @Value("${javaboard.email-domain-check.timeout-ms:1000}") int timeoutMillis) {
        environment.put(Context.INITIAL_CONTEXT_FACTORY, "com.sun.jndi.dns.DnsContextFactory");
        environment.put(Context.PROVIDER_URL, server);
        // For each name server, asked once.
        environment.put("com.sun.jndi.dns.timeout.initial", String.valueOf(timeoutMillis));
        environment.put("com.sun.jndi.dns.timeout.retries", "1");
    }

    /** {@code domain} in ASCII (punycode), without a dot at the end. */
    Answer ask(String domain) {
        try {
            var dns = new InitialDirContext(environment);
            try {
                return ask(dns, domain + ".");
            } finally {
                dns.close();
            }
        } catch (NameNotFoundException noSuchDomain) {
            return Answer.NO_MAIL;
        } catch (NamingException e) {
            // The exception's text names the domain; the log does not need it.
            log.warn("Could not ask the DNS about an email domain, so it was let through: {}", e.getClass().getSimpleName());
            return Answer.UNKNOWN;
        }
    }

    private static Answer ask(DirContext dns, String name) throws NamingException {
        var mailServers = dns.getAttributes(name, new String[]{"MX"}).get("MX");
        if (mailServers != null) {
            // "<preference> <host>"; the host "." alone means no mail.
            return mailServers.size() == 1 && String.valueOf(mailServers.get()).matches("\\d+ \\.?") ? Answer.NO_MAIL : Answer.TAKES_MAIL;
        }
        for (var type : new String[]{"A", "AAAA"}) {
            if (dns.getAttributes(name, new String[]{type}).get(type) != null) {
                return Answer.TAKES_MAIL;
            }
        }
        return Answer.NO_MAIL;
    }
}
