package com.javaboard.service.system;

import java.util.List;

/** What raises admin alerts says here which page to open about them; {@link AdminAlertLinks} finds every such bean. */
public interface AdminAlertLinkSource {

    List<AdminAlertLink> adminAlertLinks();
}
