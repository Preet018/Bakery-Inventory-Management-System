package com.bakery.inventory.security;

import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Who may call an endpoint, written once here and used on controllers as {@code @Access.Admin} etc.
 * An endpoint without one of these is open to any signed-in user (see SecurityConfig).
 */
public final class Access {

    private Access() {
    }

    @Target({ElementType.TYPE, ElementType.METHOD})
    @Retention(RetentionPolicy.RUNTIME)
    @PreAuthorize("hasRole('ADMIN')")
    public @interface Admin {
    }

    /** Back-office staff: admins and inventory managers. */
    @Target({ElementType.TYPE, ElementType.METHOD})
    @Retention(RetentionPolicy.RUNTIME)
    @PreAuthorize("hasAnyRole('ADMIN', 'INVENTORY_MANAGER')")
    public @interface Staff {
    }

    @Target({ElementType.TYPE, ElementType.METHOD})
    @Retention(RetentionPolicy.RUNTIME)
    @PreAuthorize("hasRole('INVENTORY_MANAGER')")
    public @interface InventoryManager {
    }

    @Target({ElementType.TYPE, ElementType.METHOD})
    @Retention(RetentionPolicy.RUNTIME)
    @PreAuthorize("hasRole('CUSTOMER')")
    public @interface Customer {
    }

    /** Payments: the paying customer, or an admin looking into one. */
    @Target({ElementType.TYPE, ElementType.METHOD})
    @Retention(RetentionPolicy.RUNTIME)
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public @interface CustomerOrAdmin {
    }
}
