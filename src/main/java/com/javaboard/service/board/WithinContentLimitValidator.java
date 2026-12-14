package com.javaboard.service.board;

import com.javaboard.service.settings.TextLengthLimit;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.springframework.beans.factory.BeanFactory;

/**
 * Checks {@link WithinContentLimit}; made by Spring's validator factory, which injects the bean factory to find the
 * limit named on the annotation.
 */
public class WithinContentLimitValidator implements ConstraintValidator<WithinContentLimit, String> {

    private final BeanFactory beans;
    private TextLengthLimit limit;
    private boolean document;

    public WithinContentLimitValidator(BeanFactory beans) {
        this.beans = beans;
    }

    @Override
    public void initialize(WithinContentLimit annotation) {
        this.limit = beans.getBean(annotation.limit());
        this.document = annotation.document();
    }

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        String message;
        if (document) {
            var article = (ArticleContentLimit) limit;
            if (value.length() <= article.maxDocumentLength()) {
                return true;
            }
            message = article.documentTooLong();
        } else {
            int length = TextLengthLimit.count(value);
            if (length <= limit.maxLength()) {
                return true;
            }
            message = limit.tooLong(length);
        }
        context.disableDefaultConstraintViolation();
        // The message is plain text, not a template: escape what Hibernate would read as expressions.
        context.buildConstraintViolationWithTemplate(message.replace("\\", "\\\\").replace("{", "\\{")
                .replace("}", "\\}").replace("$", "\\$")).addConstraintViolation();
        return false;
    }
}
