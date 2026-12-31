package com.javaboard.controller.admin.system;

import com.javaboard.service.system.AdminAlertLists;
import com.javaboard.service.system.AdminAlertPlace;
import org.springframework.ui.Model;

/** The screen every {@link AdminAlertPlace} has: its alerts to confirm, then the latest confirmed ones. */
public final class AdminAlertPage {

    private AdminAlertPage() {
    }

    public static String show(Model model, AdminAlertLists alerts, AdminAlertPlace place) {
        model.addAttribute("place", place);
        model.addAttribute("openAlerts", alerts.open(place));
        model.addAttribute("confirmedAlerts", alerts.confirmed(place));
        return "admin/alerts";
    }
}
