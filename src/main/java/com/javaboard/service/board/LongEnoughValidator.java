package com.javaboard.service.board;

import com.javaboard.dto.common.HiddenCharacters;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.springframework.beans.factory.BeanFactory;

/** Checks {@link LongEnough}; made by Spring's validator factory, which injects the bean factory. */
public class LongEnoughValidator implements ConstraintValidator<LongEnough, String> {

    private final BeanFactory beans;
    private MinimumLengths minimums;
    private MinimumLengths.Kind kind;

    public LongEnoughValidator(BeanFactory beans) {
        this.beans = beans;
    }

    @Override
    public void initialize(LongEnough annotation) {
        this.minimums = beans.getBean(MinimumLengths.class);
        this.kind = annotation.value();
    }

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (HiddenCharacters.showsNothing(value) || MinimumLengths.visibleCount(value) >= minimums.of(kind)) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(minimums.tooShort(kind)).addConstraintViolation();
        return false;
    }
}
