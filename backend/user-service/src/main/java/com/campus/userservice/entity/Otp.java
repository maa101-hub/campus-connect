package com.campus.userservice.entity;

import java.time.LocalDateTime;

import jakarta.persistence.*;

@Entity
@Table(name = "otp")
public class Otp {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String email;
    // Legacy column kept for one deployment so old OTP rows can finish once.
    private String otp;
    @Column(length = 100)
    private String otpHash;
    private LocalDateTime expiryTime;
    private boolean isUsed;
    private int attemptCount;
    private LocalDateTime createdAt;

    // Signup data is held here until the OTP is verified. The password is stored
    // only after BCrypt hashing and is cleared once the User record is created.
    private String signupName;
    private String signupUsername;
    private String signupPassword;
    private Long signupCollegeId;
    private String signupCollegeName;

    public Otp() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getOtp() { return otp; }
    public void setOtp(String otp) { this.otp = otp; }

    public String getOtpHash() { return otpHash; }
    public void setOtpHash(String otpHash) { this.otpHash = otpHash; }

    public LocalDateTime getExpiryTime() { return expiryTime; }
    public void setExpiryTime(LocalDateTime expiryTime) { this.expiryTime = expiryTime; }

    public boolean isUsed() { return isUsed; }
    public void setUsed(boolean used) { this.isUsed = used; }

    public int getAttemptCount() { return attemptCount; }
    public void setAttemptCount(int attemptCount) { this.attemptCount = attemptCount; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public String getSignupName() { return signupName; }
    public void setSignupName(String signupName) { this.signupName = signupName; }

    public String getSignupUsername() { return signupUsername; }
    public void setSignupUsername(String signupUsername) { this.signupUsername = signupUsername; }

    public String getSignupPassword() { return signupPassword; }
    public void setSignupPassword(String signupPassword) { this.signupPassword = signupPassword; }

    public Long getSignupCollegeId() { return signupCollegeId; }
    public void setSignupCollegeId(Long signupCollegeId) { this.signupCollegeId = signupCollegeId; }

    public String getSignupCollegeName() { return signupCollegeName; }
    public void setSignupCollegeName(String signupCollegeName) { this.signupCollegeName = signupCollegeName; }
}
