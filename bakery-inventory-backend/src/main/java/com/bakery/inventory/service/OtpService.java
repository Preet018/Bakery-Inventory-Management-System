package com.bakery.inventory.service;

import com.bakery.inventory.entity.OtpPurpose;

public interface OtpService {
    void generateAndSendOtp(String email, OtpPurpose purpose);

    boolean verifyOtp(String email, OtpPurpose purpose, String otp);
}
