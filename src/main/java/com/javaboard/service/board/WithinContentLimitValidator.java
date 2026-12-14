package com.javaboard.service.board;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.hibernate.validator.constraintvalidation.HibernateConstraintValidatorContext;

/** Checks {@link WithinContentLimit}; made by Spring's validator factory, which injects the {@link ArticleContentLimit}. */
public class WithinContentLimitValidator implements ConstraintValidator<WithinContentLimit, String> {

    private final ArticleContentLimit limit;
    private boolean document;

    public WithinContentLimitValidator(ArticleContentLimit limit) {
        this.limit = limit;
    }

    @Override
    public void initialize(WithinContentLimit annotation) {
        this.document = annotation.document();
    }

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        int max = document ? limit.maxDocumentLength() : limit.maxLength();
        if (value.length() <= max) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        var hibernate = context.unwrap(HibernateConstraintValidatorContext.class)
                .addMessageParameter("max", String.format("%,d", limit.maxLength()))
                .addMessageParameter("lines", limit.lines());
        if (document) {
            hibernate.buildConstraintViolationWithTemplate(
                    "본문이 너무 깁니다. 글자는 {max}자(약 {lines}줄)까지입니다. 내용을 줄이거나 나누어 올려 주세요.")
                    .addConstraintViolation();
        } else {
            hibernate.addMessageParameter("length", String.format("%,d", value.length()))
                    .buildConstraintViolationWithTemplate(
                            "내용은 {max}자(약 {lines}줄) 이하로 입력하세요. 지금 {length}자입니다.")
                    .addConstraintViolation();
        }
        return false;
    }
}
