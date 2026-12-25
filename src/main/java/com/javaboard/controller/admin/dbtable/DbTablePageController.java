package com.javaboard.controller.admin.dbtable;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.dto.dbtable.DbTableSort;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.dbtable.DbTableService;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/** The DB table screens: the size of every table, and the fields and indexes of one. Nothing in the tables is read. */
@AdminMenu(value = DbTableService.MENU, label = "DB 테이블", superAdminOnly = true, group = "관리자", order = 72,
        icon = "M20.25 6.375c0 2.278-3.694 4.125-8.25 4.125S3.75 8.653 3.75 6.375m16.5 0c0-2.278-3.694-4.125-8.25-4.125S3.75 4.097 3.75 6.375m16.5 0v11.25c0 2.278-3.694 4.125-8.25 4.125s-8.25-1.847-8.25-4.125V6.375m16.5 0v3.75m-16.5-3.75v3.75m16.5 0v3.75C20.25 16.153 16.556 18 12 18s-8.25-1.847-8.25-4.125v-3.75m16.5 0c0 2.278-3.694 4.125-8.25 4.125s-8.25-1.847-8.25-4.125")
@AdminPage
public class DbTablePageController {

    private final DbTableService service;

    public DbTablePageController(DbTableService service) {
        this.service = service;
    }

    @GetMapping(value = "/admin/db-tables", produces = MediaType.TEXT_HTML_VALUE)
    public String tables(@RequestParam(defaultValue = "") String q, @RequestParam(required = false) String sort,
                         @RequestParam(required = false) String dir, Model model) {
        var column = DbTableSort.of(sort);
        model.addAttribute("list", service.tables(q, column, column.ascending(dir)));
        model.addAttribute("columns", DbTableSort.values());
        return "admin/db-tables";
    }

    @GetMapping(value = "/admin/db-tables/{name}", produces = MediaType.TEXT_HTML_VALUE)
    public String table(@PathVariable String name, Model model) {
        model.addAttribute("table", service.table(name));
        return "admin/db-table";
    }
}
