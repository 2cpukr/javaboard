package com.javaboard.service.settings;

import java.util.List;

/**
 * Implemented by beans that refuse too many requests or actions: the limits they apply now, with the values set.
 * {@link AppliedLimitList} collects every implementation for the throttling screen, so a new limit is shown by
 * declaring it here.
 */
public interface AppliedLimits {

    List<AppliedLimit> appliedLimits();
}
