package com.javaboard.service.block;

import jakarta.validation.Validator;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** The blocked email domains in the settings file. */
@Component
@Order(30)
class EmailDomainBlocksFilePart extends AccessBlockFilePart {

    EmailDomainBlocksFilePart(AccessBlockStore store, Validator validator) {
        super(store, EmailDomainBlockAdminService.KIND, "이메일 도메인 차단", validator);
    }

    @Override
    public String key() {
        return "emailDomainBlocks";
    }

    @Override
    Optional<Checked> check(String value, Upload upload) {
        return EmailDomain.parse(value).map(domain -> new Checked(domain.name(), domain.display(), null));
    }

    @Override
    String invalid() {
        return EmailDomain.INVALID;
    }

    @Override
    String unit() {
        return "도메인";
    }
}
