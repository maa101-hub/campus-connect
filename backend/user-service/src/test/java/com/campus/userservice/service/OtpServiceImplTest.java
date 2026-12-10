package com.campus.userservice.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Properties;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.mail.BodyPart;
import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import com.campus.userservice.dto.SignUpRequest;
import com.campus.userservice.entity.Otp;
import com.campus.userservice.entity.User;
import com.campus.userservice.repository.OtpRepository;
import com.campus.userservice.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class OtpServiceImplTest {

    private static final Pattern OTP_PATTERN = Pattern.compile("code is: (\\d{6})");

    @Mock
    private OtpRepository otpRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private JavaMailSender mailSender;

    private BCryptPasswordEncoder passwordEncoder;
    private OtpServiceImpl service;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        service = new OtpServiceImpl(
                otpRepository,
                userRepository,
                mailSender,
                passwordEncoder,
                "no-reply@campusconnect.test");
    }

    @Test
    void signupStoresOnlyHashedOtpAndPendingSignupData() throws Exception {
        SignUpRequest request = new SignUpRequest();
        request.setName("Asha Student");
        request.setEmail("  ASHA@EXAMPLE.COM ");
        request.setUsername("asha");
        request.setPassword("StrongPass1!");
        request.setCollegeId(42L);
        request.setCollegeName("Campus University");

        when(userRepository.findByEmail("asha@example.com")).thenReturn(Optional.empty());
        when(userRepository.existsByUsername("asha")).thenReturn(false);
        when(otpRepository.findTopByEmailOrderByExpiryTimeDesc("asha@example.com"))
                .thenReturn(Optional.empty());
        when(otpRepository.save(any(Otp.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(mailSender.createMimeMessage())
                .thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        service.sendSignupOtp(request);

        ArgumentCaptor<Otp> otpCaptor = ArgumentCaptor.forClass(Otp.class);
        verify(otpRepository).save(otpCaptor.capture());
        Otp savedOtp = otpCaptor.getValue();

        assertEquals("asha@example.com", savedOtp.getEmail());
        assertEquals("Asha Student", savedOtp.getSignupName());
        assertEquals("asha", savedOtp.getSignupUsername());
        assertTrue(passwordEncoder.matches("StrongPass1!", savedOtp.getSignupPassword()));
        assertNotNull(savedOtp.getOtpHash());
        assertEquals(null, savedOtp.getOtp());

        ArgumentCaptor<MimeMessage> mailCaptor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(mailCaptor.capture());
        Object mailContent = mailCaptor.getValue().getContent();
        assertTrue(mailContent instanceof Multipart);
        String mailText = extractText(mailContent);
        assertTrue(mailText.contains("CampusConnect"));
        Matcher matcher = OTP_PATTERN.matcher(mailText);
        assertTrue(matcher.find());
        assertTrue(passwordEncoder.matches(matcher.group(1), savedOtp.getOtpHash()));
    }

    private static String extractText(Object content) throws Exception {
        if (content instanceof String text) {
            return text;
        }
        if (content instanceof Multipart multipart) {
            StringBuilder result = new StringBuilder();
            for (int i = 0; i < multipart.getCount(); i++) {
                BodyPart part = multipart.getBodyPart(i);
                result.append(extractText(part.getContent()));
            }
            return result.toString();
        }
        return "";
    }

    @Test
    void successfulSignupOtpCreatesVerifiedUserAndConsumesOtp() {
        Otp otp = new Otp();
        otp.setEmail("asha@example.com");
        otp.setOtpHash(passwordEncoder.encode("123456"));
        otp.setExpiryTime(LocalDateTime.now().plusMinutes(5));
        otp.setUsed(false);
        otp.setAttemptCount(0);
        otp.setSignupName("Asha Student");
        otp.setSignupUsername("asha");
        otp.setSignupPassword(passwordEncoder.encode("StrongPass1!"));
        otp.setSignupCollegeId(42L);
        otp.setSignupCollegeName("Campus University");

        when(otpRepository.findTopByEmailOrderByExpiryTimeDesc("asha@example.com"))
                .thenReturn(Optional.of(otp));
        when(userRepository.findByEmail("asha@example.com")).thenReturn(Optional.empty());
        when(userRepository.existsByUsername("asha")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(otpRepository.save(any(Otp.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.verifyOtp("ASHA@EXAMPLE.COM", "123456");

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        User savedUser = userCaptor.getValue();
        assertEquals("asha@example.com", savedUser.getEmail());
        assertEquals("asha", savedUser.getUsername());
        assertTrue(savedUser.isEmailVerified());

        assertTrue(otp.isUsed());
        assertEquals(null, otp.getOtpHash());
        assertEquals(null, otp.getSignupPassword());
        assertFalse(otp.getAttemptCount() > 0);
    }
}
