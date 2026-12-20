package com.bakery.inventory.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.bakery.inventory.dto.supplier.SupplierRequest;
import com.bakery.inventory.dto.supplier.SupplierResponse;

import java.util.List;

public interface SupplierService {

    SupplierResponse createSupplier(SupplierRequest request);

    /** Null filters mean any; {@code name} matches the name only, {@code text} the number, name, email, phone or address. */
    Page<SupplierResponse> searchSuppliers(Boolean active, String name, String text, Pageable pageable);

    SupplierResponse getSupplierById(Integer id);

    SupplierResponse updateSupplier(Integer id, SupplierRequest request);

    void deactivateSupplier(Integer id);

    void activateSupplier(Integer id);
}