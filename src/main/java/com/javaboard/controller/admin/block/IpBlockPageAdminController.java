package com.javaboard.controller.admin.block;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.block.IpBlockAdminService;
import com.javaboard.service.block.IpBlockReasons;
import com.javaboard.service.block.ProtectedAddress;
import com.javaboard.service.block.ProtectedAddresses;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** The IP block screen: addresses and ranges refused on the public site, and the ones that must not be. */
@AdminMenu(value = IpBlockAdminService.MENU, label = "IP 차단", group = "차단", order = 20,
        icon = "M12 9v3.75m0-10.036A11.959 11.959 0 0 1 3.598 6 11.99 11.99 0 0 0 3 9.75c0 5.592 3.824 10.29 9 11.622 5.176-1.332 9-6.03 9-11.622 0-1.31-.21-2.571-.598-3.751h-.152c-3.196 0-6.1-1.25-8.25-3.286Zm0 13.036h.008v.008H12v-.008Z")
@AdminPage
public class IpBlockPageAdminController {

    private final IpBlockAdminService service;
    private final ProtectedAddresses protectedAddresses;
    private final IpBlockReasons reasons;

    public IpBlockPageAdminController(IpBlockAdminService service, ProtectedAddresses protectedAddresses,
                                      IpBlockReasons reasons) {
        this.service = service;
        this.protectedAddresses = protectedAddresses;
        this.reasons = reasons;
    }

    @GetMapping(value = "/admin/ip-blocks", produces = MediaType.TEXT_HTML_VALUE)
    public String ipBlocks(HttpServletRequest request, Model model) {
        var blocks = service.findAll(request.getRemoteAddr());
        model.addAttribute("blocks", blocks);
        model.addAttribute("reasons", reasons.of(blocks));
        model.addAttribute("protectedAddresses", protectedAddresses.addresses().stream().map(ProtectedAddress::line).toList());
        model.addAttribute("myAddress", request.getRemoteAddr());
        return "admin/ip-blocks";
    }
}
