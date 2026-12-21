package com.javaboard.domain.menu;

import com.javaboard.domain.common.OrderedGroup;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** A group of the admin sidebar (V28 {@code admin_menu_groups}), named and ordered by super administrators. */
@Entity
@Table(name = "admin_menu_groups", uniqueConstraints =
        @UniqueConstraint(name = "uk_admin_menu_groups_name", columnNames = "name"))
public class AdminMenuGroup extends OrderedGroup {

    protected AdminMenuGroup() {
    }

    public AdminMenuGroup(String name, int sortOrder) {
        super(name, sortOrder);
    }
}
