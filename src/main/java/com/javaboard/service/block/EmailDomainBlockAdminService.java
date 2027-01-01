package com.javaboard.service.block;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.security.AccessBlock;
import com.javaboard.dto.block.EmailDomainBlockAdminView;
import com.javaboard.dto.block.EmailDomainBlockRequest;
import com.javaboard.dto.block.EmailDomainBlockResult;
import com.javaboard.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Email domain blocks on the admin menu {@value #MENU}: domains ({@link EmailDomain}) members may not use for their
 * email ({@link BlockedEmailDomains}). Several are added at once; one already blocked is skipped, one that is not a
 * domain refuses the whole request. Stored and audited through {@link AccessBlockStore}.
 */
@Service
public class EmailDomainBlockAdminService {

    public static final String MENU = "email-domain-blocks";
    /** Domains one registration may add. */
    public static final int MAX_PER_REQUEST = 500;

    static final AccessBlockStore.Kind KIND = new AccessBlockStore.Kind(AccessBlock.TYPE_EMAIL_DOMAIN, "domains",
            "이메일 도메인 차단을 찾을 수 없습니다.", "이미 등록된 도메인입니다: ",
            AuditAction.EMAIL_DOMAIN_BLOCK_CREATE, AuditAction.EMAIL_DOMAIN_BLOCK_UPDATE, AuditAction.EMAIL_DOMAIN_BLOCK_DELETE);

    private static final Pattern SEPARATORS = Pattern.compile("[\\s,;]+");

    private final AccessBlockStore store;
    private final EmailDomainUsers users;

    public EmailDomainBlockAdminService(AccessBlockStore store, EmailDomainUsers users) {
        this.store = store;
        this.users = users;
    }

    /** How many members use the domain or one below it now; 400 when it is not a domain. */
    @Transactional(readOnly = true)
    public long membersUsing(String domain) {
        return users.count(EmailDomain.parse(domain)
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "domain", EmailDomain.INVALID)));
    }

    /** Every email domain block, newest first. */
    @Transactional(readOnly = true)
    public List<EmailDomainBlockAdminView> findAll() {
        var now = Instant.now();
        return store.list(KIND).stream().map(block -> toView(block, now)).toList();
    }

    @Transactional
    public EmailDomainBlockResult create(EmailDomainBlockRequest request) {
        var added = new ArrayList<String>();
        var skipped = new ArrayList<String>();
        for (var domain : domains(request)) {
            if (store.exists(KIND, domain.name())) {
                skipped.add(domain.display());
            } else {
                store.create(KIND, domain.name(), request.reason(), request.expiresOn());
                added.add(domain.display());
            }
        }
        return new EmailDomainBlockResult(added, skipped);
    }

    @Transactional
    public EmailDomainBlockAdminView update(Long id, EmailDomainBlockRequest request) {
        var domains = domains(request);
        if (domains.size() != 1) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, KIND.field(), "수정할 때는 도메인을 하나만 입력하세요.");
        }
        var block = store.update(KIND, id, domains.getFirst().name(), request.reason(), request.expiresOn());
        return toView(block, Instant.now());
    }

    @Transactional
    public void delete(Long id) {
        store.delete(KIND, id);
    }

    /** The distinct domains of the request in their order; 400 naming the first entry that is not a domain. */
    private static List<EmailDomain> domains(EmailDomainBlockRequest request) {
        var domains = new LinkedHashSet<EmailDomain>();
        for (var entry : SEPARATORS.split(request.domains() == null ? "" : request.domains())) {
            if (entry.isEmpty()) {
                continue;
            }
            domains.add(EmailDomain.parse(entry).orElseThrow(() ->
                    new BusinessException(HttpStatus.BAD_REQUEST, KIND.field(), EmailDomain.INVALID + " (" + shorten(entry) + ")")));
        }
        if (domains.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, KIND.field(), "차단할 도메인을 입력하세요.");
        }
        if (domains.size() > MAX_PER_REQUEST) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, KIND.field(),
                    "한 번에 " + MAX_PER_REQUEST + "개까지 등록할 수 있습니다.");
        }
        return List.copyOf(domains);
    }

    private static String shorten(String entry) {
        return entry.length() > 40 ? entry.substring(0, 40) + "…" : entry;
    }

    private EmailDomainBlockAdminView toView(AccessBlock block, Instant now) {
        var domain = new EmailDomain(block.getBlockValue());
        var display = domain.display();
        return new EmailDomainBlockAdminView(block.getId(), display, display.equals(domain.name()) ? null : domain.name(),
                block.getReason(), store.expiresOn(block), block.activeAt(now), store.createdAt(block));
    }
}
