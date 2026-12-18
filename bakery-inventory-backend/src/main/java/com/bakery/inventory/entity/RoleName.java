package com.bakery.inventory.entity;

/** The rows of the role table; their names are what {@link Role#getName()} holds. */
public enum RoleName {
    ADMIN,
    INVENTORY_MANAGER,
    CUSTOMER;

    /** Back-office roles that may see every customer's orders. */
    public boolean isStaff() {
        return this == ADMIN || this == INVENTORY_MANAGER;
    }
}
