package com.campus.userservice.service;

import java.time.LocalDateTime;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Objects;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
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

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(
                    message,
                    true,
                    StandardCharsets.UTF_8.name());
            helper.setFrom(Objects.requireNonNull(mailUsername));
            helper.setTo(Objects.requireNonNull(otpEntity.getEmail()));
            helper.setSubject("CampusConnect verification code");
            helper.setText(
                    Objects.requireNonNull(buildPlainTextEmail(rawOtp)),
                    Objects.requireNonNull(buildHtmlEmail(rawOtp)));

            mailSender.send(message);
            log.info("OTP sent to {}", otpEntity.getEmail());
        } catch (MessagingException | MailException ex) {
            log.error("Failed to send signup OTP to {}", otpEntity.getEmail(), ex);
            throw new BadRequestException("Unable to send verification email. Please try again later.");
        }
    }

    private String buildPlainTextEmail(String rawOtp) {
        return String.format(
                "Welcome to CampusConnect.%n%n"
                        + "Your verification code is: %s%n%n"
                        + "This code expires in 5 minutes. If you did not request this, you can ignore this email.",
                rawOtp);
    }

    private String buildHtmlEmail(String rawOtp) {
        return """
                <!doctype html>
                <html lang="en">
                <head>
                  <meta charset="utf-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1.0">
                  <title>CampusConnect verification code</title>
                  <style>
                    @keyframes otpPulse {
                      0%, 100% { transform: scale(1); box-shadow: 0 12px 30px rgba(124, 58, 237, 0.16); }
                      50% { transform: scale(1.018); box-shadow: 0 16px 38px rgba(124, 58, 237, 0.28); }
                    }
                    @media (prefers-reduced-motion: reduce) {
                      .otp-code { animation: none !important; }
                    }
                    @media only screen and (max-width: 600px) {
                      .email-pad { padding: 20px 12px !important; }
                      .email-card-pad { padding: 28px 22px !important; }
                      .otp-code { font-size: 31px !important; letter-spacing: 7px !important; }
                    }
                  </style>
                </head>
                <body style="margin:0; padding:0; background:#f4f7fb; color:#1e293b; font-family:'Trebuchet MS', 'Segoe UI', sans-serif;">
                  <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="width:100%; background:#f4f7fb;">
                    <tr>
                      <td class="email-pad" align="center" style="padding:36px 16px;">
                        <table role="presentation" class="email-card" width="100%" cellspacing="0" cellpadding="0" border="0" style="width:100%; max-width:560px; background:#ffffff; border-radius:18px; overflow:hidden; box-shadow:0 16px 44px rgba(15, 23, 42, 0.10);">
                          <tr>
                            <td style="padding:28px 32px 34px; background:#17112f;">
                              <table role="presentation" cellspacing="0" cellpadding="0" border="0">
                                <tr>
                                  <td style="width:44px; height:44px; border-radius:13px; background:#7c3aed; color:#ffffff; font-size:17px; font-weight:800; letter-spacing:-1px; text-align:center; vertical-align:middle;">CC</td>
                                  <td style="padding-left:12px; color:#ffffff; font-size:20px; font-weight:800; letter-spacing:-0.4px;">Campus<span style="color:#a78bfa;">Connect</span></td>
                                </tr>
                              </table>
                              <h1 style="margin:30px 0 10px; color:#ffffff; font-size:30px; line-height:1.18; letter-spacing:-0.7px; font-weight:800;">Verify your email</h1>
                              <p style="margin:0; max-width:420px; color:#d8d2e8; font-size:15px; line-height:1.65;">You’re one step away from joining your campus community. Enter this code to finish signing up.</p>
                            </td>
                          </tr>
                          <tr>
                            <td class="email-card-pad" style="padding:34px 32px 30px;">
                              <p style="margin:0 0 12px; color:#64748b; font-size:12px; font-weight:800; letter-spacing:1.6px; text-transform:uppercase;">Your verification code</p>
                              <div class="otp-code" style="display:block; padding:22px 18px; background:#f5f3ff; border:1px solid #ddd6fe; border-radius:15px; color:#5b21b6; font-family:'Trebuchet MS', 'Segoe UI', sans-serif; font-size:38px; line-height:1; font-weight:800; letter-spacing:11px; text-align:center; text-indent:11px; animation:otpPulse 2.2s ease-in-out infinite;">{{OTP}}</div>
                              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="margin-top:18px;">
                                <tr>
                                  <td style="width:22px; color:#7c3aed; font-size:16px; vertical-align:top;">&#9679;</td>
                                  <td style="color:#475569; font-size:14px; line-height:1.55;"><strong style="color:#1e293b;">Expires in 5 minutes.</strong> Please enter the code soon.</td>
                                </tr>
                              </table>
                              <div style="height:1px; margin:26px 0 22px; background:#e2e8f0;"></div>
                              <p style="margin:0; color:#64748b; font-size:13px; line-height:1.65;">If you didn’t request this code, you can safely ignore this email. Your account stays protected.</p>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:20px 32px 24px; background:#fafafa; border-top:1px solid #eef2f7;">
                              <p style="margin:0; color:#94a3b8; font-size:12px; line-height:1.6;">This is an automated message from CampusConnect. Please don’t reply to this email.</p>
                              <p style="margin:8px 0 0; color:#94a3b8; font-size:12px;">© CampusConnect · Built for students</p>
                            </td>
                          </tr>
                        </table>
                      </td>
                    </tr>
                  </table>
                </body>
                </html>
                """.replace("{{OTP}}", rawOtp);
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
