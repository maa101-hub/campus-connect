package com.campus.userservice.controller;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletResponse;

import java.time.Duration;

import com.campus.userservice.dto.ForgotPasswordRequest;
import com.campus.userservice.dto.LoginRequest;
import com.campus.userservice.dto.LoginResponse;
import com.campus.userservice.dto.ResetPasswordRequest;
import com.campus.userservice.dto.SignUpRequest;
import com.campus.userservice.response.ApiResponse;
import com.campus.userservice.service.OtpService;
import com.campus.userservice.service.UserService;

import jakarta.validation.Valid;
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserService userService;
    private final OtpService otpService;
    private final boolean secureCookie;
    private final long tokenExpiration;

    public AuthController(
            UserService userService,
            OtpService otpService,
            @Value("${app.auth.cookie-secure:false}") boolean secureCookie,
            @Value("${jwt.expiration}") long tokenExpiration) {
        this.userService = userService;
        this.otpService = otpService;
        this.secureCookie = secureCookie;
        this.tokenExpiration = tokenExpiration;
    }
    private static final Logger log = LoggerFactory.getLogger(AuthController.class);
    @PostMapping("/signup")
    public ApiResponse<?> signup(@Valid @RequestBody SignUpRequest request) {

        log.info("➡️ Signup request received for email: {}", request.getEmail());

        otpService.sendSignupOtp(request);

        return ApiResponse.success(null, "Verification OTP sent successfully");
    }
    @PostMapping("/login")
    public ApiResponse<?> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletResponse httpResponse) {

        LoginResponse response = userService.loginUser(request);
        String token = response.getToken();
        ResponseCookie cookie = ResponseCookie.from("access_token", token)
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Lax")
                .path("/")
                .maxAge(Duration.ofMillis(tokenExpiration))
                .build();
        httpResponse.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        response.setToken(null);

        return ApiResponse.success(response, "Login successful");
    }

    @PostMapping("/logout")
    public ApiResponse<?> logout(HttpServletResponse httpResponse) {
        ResponseCookie cookie = ResponseCookie.from("access_token", "")
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Lax")
                .path("/")
                .maxAge(Duration.ZERO)
                .build();
        httpResponse.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        return ApiResponse.success(null, "Logged out successfully");
    }
    @PostMapping("/forgot-password")
    public ApiResponse<?> forgotPassword(
        @Valid @RequestBody ForgotPasswordRequest request) {

        userService.forgotPassword(request.getEmail());

        return ApiResponse.success(
            null,
            "OTP sent successfully");
    }
    @PostMapping("/reset-password")
    public ApiResponse<?> resetPassword(
        @Valid @RequestBody ResetPasswordRequest request) {

        userService.resetPassword(request);

        return ApiResponse.success(
            null,
            "Password reset successfully");
    }
}
