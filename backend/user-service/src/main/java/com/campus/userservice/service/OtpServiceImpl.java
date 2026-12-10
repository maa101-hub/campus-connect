package com.campus.userservice.service;

import java.time.LocalDateTime;
import java.security.SecureRandom;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campus.userservice.dto.SignUpRequest;
import com.campus.userservice.entity.Otp;
import com.campus.userservice.entity.User;
import com.campus.userservice.entity.Role;
import com.campus.userservice.entity.VerificationStatus;
import com.campus.userservice.exception.BadRequestException;
import com.campus.userservice.exception.DuplicateResourceException;
import com.campus.userservice.repository.OtpRepository;
import com.campus.userservice.repository.UserRepository;

@Service
public class OtpServiceImpl implements OtpService {

    private static final Logger log = LoggerFactory.getLogger(OtpServiceImpl.class);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int MAX_OTP_ATTEMPTS = 5;
    private static final int RESEND_COOLDOWN_SECONDS = 60;

    private final OtpRepository otpRepository;
    private final UserRepository userRepository;
    private final JavaMailSender mailSender;
    private final BCryptPasswordEncoder passwordEncoder;
    private final String mailUsername;

    public OtpServiceImpl(
            OtpRepository otpRepository,
            UserRepository userRepository,
            JavaMailSender mailSender,
            BCryptPasswordEncoder passwordEncoder,
            @Value("${spring.mail.username:}") String mailUsername) {
        this.otpRepository = otpRepository;
        this.userRepository = userRepository;
        this.mailSender = mailSender;
        this.passwordEncoder = passwordEncoder;
        this.mailUsername = mailUsername;
    }

    @Override
    @Transactional
    public void sendOtp(String email) {
        String normalizedEmail = normalizeEmail(email);
        log.info("Generating OTP for email: {}", normalizedEmail);

        sendOtpRecord(createOtp(normalizedEmail));
    }

    @Override
    @Transactional
    public void sendSignupOtp(SignUpRequest request) {
        String email = normalizeEmail(request.getEmail());
        User existingUser = userRepository.findByEmail(email).orElse(null);
        if (existingUser != null && existingUser.isEmailVerified()) {
            throw new DuplicateResourceException("Email already exists");
        }

        if (userRepository.existsByUsername(request.getUsername())
                && (existingUser == null || !request.getUsername().equals(existingUser.getUsername()))) {
            throw new DuplicateResourceException("Username already exists");
        }

        Otp signupOtp = createOtp(email);
        signupOtp.setSignupName(request.getName());
        signupOtp.setSignupUsername(request.getUsername());
        signupOtp.setSignupPassword(passwordEncoder.encode(request.getPassword()));
        signupOtp.setSignupCollegeId(request.getCollegeId());
        signupOtp.setSignupCollegeName(request.getCollegeName());
        sendOtpRecord(signupOtp);
    }

    @Override
    @Transactional(noRollbackFor = BadRequestException.class)
    public void verifyOtp(String email, String otp) {
        String normalizedEmail = normalizeEmail(email);
        log.info("Verifying OTP for email: {}", normalizedEmail);

        Otp otpEntity = otpRepository
                .findTopByEmailOrderByExpiryTimeDesc(normalizedEmail)
                .orElseThrow(() -> new BadRequestException("OTP not found"));

        if (otpEntity.isUsed()) {
            throw new BadRequestException("OTP already used");
        }
        if (otpEntity.getAttemptCount() >= MAX_OTP_ATTEMPTS) {
            otpEntity.setUsed(true);
            otpRepository.save(otpEntity);
            throw new BadRequestException("Too many invalid attempts. Request a new code.");
        }
        if (otpEntity.getExpiryTime().isBefore(LocalDateTime.now())) {
            throw new BadRequestException("OTP expired");
        }

        boolean matches = otp != null
                && otp.length() == 6
                && otpEntity.getOtpHash() != null
                ? passwordEncoder.matches(otp, otpEntity.getOtpHash())
                : otp != null && otpEntity.getOtp() != null && otpEntity.getOtp().equals(otp);
        if (!matches) {
            int attempts = otpEntity.getAttemptCount() + 1;
            otpEntity.setAttemptCount(attempts);
            if (attempts >= MAX_OTP_ATTEMPTS) {
                otpEntity.setUsed(true);
            }
            otpRepository.save(otpEntity);
            throw new BadRequestException(
                    attempts >= MAX_OTP_ATTEMPTS
                            ? "Too many invalid attempts. Request a new code."
                            : "Invalid OTP");
        }

        if (otpEntity.getSignupUsername() != null) {
            completeSignup(normalizedEmail, otpEntity);
        } else {
            User user = userRepository.findByEmail(normalizedEmail)
                    .orElseThrow(() -> new BadRequestException("User not found"));
            user.setEmailVerified(true);
            userRepository.save(user);
        }

        otpEntity.setUsed(true);
        otpEntity.setOtp(null);
        otpEntity.setOtpHash(null);
        otpEntity.setAttemptCount(0);
        otpEntity.setSignupName(null);
        otpEntity.setSignupUsername(null);
        otpEntity.setSignupPassword(null);
        otpEntity.setSignupCollegeId(null);
        otpEntity.setSignupCollegeName(null);
        otpRepository.save(otpEntity);

        log.info("OTP verified successfully for email: {}", email);
    }

    private Otp createOtp(String email) {
        Otp otpEntity = new Otp();
        otpEntity.setEmail(email);
        otpEntity.setExpiryTime(LocalDateTime.now().plusMinutes(5));
        otpEntity.setUsed(false);
        otpEntity.setAttemptCount(0);
        otpEntity.setCreatedAt(LocalDateTime.now());
        return otpEntity;
    }

    private void sendOtpRecord(Otp otpEntity) {
        if (mailUsername == null || mailUsername.isBlank()) {
            log.error("MAIL_USERNAME is not configured; cannot send signup OTP to {}", otpEntity.getEmail());
            throw new BadRequestException("Email delivery is not configured");
        }

        LocalDateTime now = LocalDateTime.now();
        Otp previousOtp = otpRepository
                .findTopByEmailOrderByExpiryTimeDesc(otpEntity.getEmail())
                .orElse(null);
        if (previousOtp != null
                && !previousOtp.isUsed()
                && previousOtp.getExpiryTime() != null
                && previousOtp.getExpiryTime().isAfter(now)
                && previousOtp.getCreatedAt() != null
                && previousOtp.getCreatedAt().plusSeconds(RESEND_COOLDOWN_SECONDS).isAfter(now)) {
            throw new BadRequestException("Please wait before requesting another code");
        }

        String rawOtp = String.valueOf(SECURE_RANDOM.nextInt(900000) + 100000);
        otpEntity.setOtpHash(passwordEncoder.encode(rawOtp));
        otpRepository.save(otpEntity);

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(mailUsername);
        message.setTo(otpEntity.getEmail());
        message.setSubject("CampusConnect verification code");
        message.setText(String.format(
                "Welcome to CampusConnect!%n%n"
                        + "Your verification code is: %s%n%n"
                        + "This code expires in 5 minutes. If you did not request this, you can ignore this email.",
                rawOtp));

        try {
            mailSender.send(message);
            log.info("OTP sent to {}", otpEntity.getEmail());
        } catch (MailException ex) {
            log.error("Failed to send signup OTP to {}", otpEntity.getEmail(), ex);
            throw new BadRequestException("Unable to send verification email. Please try again later.");
        }
    }

    private void completeSignup(String email, Otp signupOtp) {
        User user = userRepository.findByEmail(email).orElseGet(User::new);

        if (user.isEmailVerified()) {
            throw new BadRequestException("Email is already verified");
        }

        if (userRepository.existsByUsername(signupOtp.getSignupUsername())
                && !signupOtp.getSignupUsername().equals(user.getUsername())) {
            throw new BadRequestException("Username already exists");
        }

        user.setName(signupOtp.getSignupName());
        user.setEmail(email);
        user.setUsername(signupOtp.getSignupUsername());
        user.setPassword(signupOtp.getSignupPassword());
        user.setCollegeId(signupOtp.getSignupCollegeId());
        user.setCollegeName(signupOtp.getSignupCollegeName());
        user.setVerificationStatus(VerificationStatus.PENDING);
        user.setEmailVerified(true);
        user.setRole(Role.USER);
        if (user.getCreatedAt() == null) {
            user.setCreatedAt(LocalDateTime.now());
        }
        user.setUpdatedAt(LocalDateTime.now());
        userRepository.save(user);
    }

    private String normalizeEmail(String email) {
        String normalized = email == null ? "" : email.trim().toLowerCase(java.util.Locale.ROOT);
        if (normalized.isBlank()) {
            throw new BadRequestException("Email is required");
        }
        return normalized;
    }
}
