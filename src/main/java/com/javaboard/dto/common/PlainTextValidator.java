package com.javaboard.dto.common;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/** Checks {@link PlainText}. */
public class PlainTextValidator implements ConstraintValidator<PlainText, CharSequence> {

    private boolean multiline;

    @Override
    public void initialize(PlainText annotation) {
        this.multiline = annotation.multiline();
    }

    @Override
    public boolean isValid(CharSequence value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        if (value.codePoints().anyMatch(this::refused)) {
            return false;
        }
        var misleading = MisleadingText.refusal(value);
        if (misleading != null) {
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(misleading).addConstraintViolation();
        }
        return misleading == null;
    }

    private boolean refused(int codePoint) {
        if (multiline && (codePoint == '\n' || codePoint == '\r' || codePoint == '\t')) {
            return false;
        }
        return Character.isISOControl(codePoint);
    }
}
