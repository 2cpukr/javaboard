package com.javaboard.service.request;

import com.javaboard.dto.board.HoldsLinks;
import com.javaboard.exception.InvalidFieldsException;
import com.javaboard.service.web.ProductLinks;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/**
 * Checks a web form object built from an app's or an AI app's request with the form's own rules (required, lengths,
 * control characters, banned words), so they and the pages refuse the same things. A refusal is 400 with the message the
 * page would show, and why for every field ({@code errors}). Affiliate links in a post or a comment become the product's
 * own ({@link ProductLinks}), so call it outside a transaction.
 */
@Component
public class CheckedForms {

    private final Validator validator;
    private final ProductLinks products;

    public CheckedForms(Validator validator, ProductLinks products) {
        this.products = products;
        this.validator = validator;
    }

    public <T> T checked(T form) {
        var errors = new TreeMap<String, List<String>>();
        validator.validate(form).forEach(violation -> errors
                .computeIfAbsent(violation.getPropertyPath().toString(), field -> new ArrayList<>())
                .add(violation.getMessage()));
        if (!errors.isEmpty()) {
            throw new InvalidFieldsException(errors);
        }
        if (form instanceof HoldsLinks written) {
            products.replaceIn(written);
        }
        return form;
    }
}
