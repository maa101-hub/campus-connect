package com.campus.userservice.service;

import com.campus.userservice.dto.SignUpRequest;

public interface OtpService {
    void sendOtp(String email);
    void sendSignupOtp(SignUpRequest request);
    void verifyOtp(String email, String otp);
}
