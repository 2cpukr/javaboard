package com.javaboard.controller.site;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Keeps what the {@link SitePage} advices gave a page for the page that stands in for it when the controller refuses: an
 * {@code @ExceptionHandler} starts from an empty model, so a signed-in member would see the page of a visitor. The
 * handler calls {@link #restore}; nothing is read again.
 */
@ControllerAdvice(annotations = SitePage.class)
public class SiteLayoutModel {

    private static final String KEPT = SiteLayoutModel.class.getName() + ".kept";

    /** The request's own model: the advices that run after this one add to it too. */
    @ModelAttribute
    public void keep(HttpServletRequest request, Model model) {
        request.setAttribute(KEPT, model);
    }

    /** Gives the layout's attributes to the refusal's {@code model}; what that already has stays. */
    public static void restore(HttpServletRequest request, Model model) {
        if (request.getAttribute(KEPT) instanceof Model kept) {
            model.mergeAttributes(kept.asMap());
        }
    }
}
