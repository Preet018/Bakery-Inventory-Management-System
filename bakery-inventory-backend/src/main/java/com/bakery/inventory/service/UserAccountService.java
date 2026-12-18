package com.bakery.inventory.service;

import com.bakery.inventory.dto.useraccount.*;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface UserAccountService {
    List<UserAccountResponse> getAllUsers();

    Page<UserAccountResponse> getInventoryManagers(Pageable pageable);

    UserAccountResponse getUserById(Integer id);

    UserAccountResponse updateUser(Integer id, UserAccountUpdateRequest request);

    AdminDeletionOtpResponse requestDeletionOtp(Integer adminUserId, Integer targetManagerId, AdminDeletionOtpRequest request);

    AdminDeletionVerifyResponse verifyDeletionOtp(Integer adminUserId, Integer targetManagerId, AdminDeletionVerifyRequest request);

    void confirmDeleteInventoryManager(Integer adminUserId, Integer targetManagerId, AdminDeletionConfirmRequest request);

    void deactivateInventoryManager(Integer id);

    void reactivateInventoryManager(Integer id);
}