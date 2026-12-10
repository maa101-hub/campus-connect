package com.campus.userservice.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import com.campus.userservice.dto.*;
import com.campus.userservice.entity.*;
import com.campus.userservice.exception.BadRequestException;
import com.campus.userservice.exception.DuplicateResourceException;
import com.campus.userservice.repository.UserRepository;
import com.campus.userservice.repository.MessageRepository;
import com.campus.userservice.security.JwtUtil;
import com.campus.userservice.event.MessageEvent;
import com.campus.userservice.event.ReadReceiptEvent;
import com.campus.userservice.event.RealtimeEventPublisher;

@Service
public class UserServiceImpl implements UserService {

	private final UserRepository userRepository;
	private final BCryptPasswordEncoder passwordEncoder;
	private final OtpService otpService;
	private final JwtUtil jwtUtil;
	private final MessageRepository messageRepository;
	private final RealtimeEventPublisher realtimeEventPublisher;

	public UserServiceImpl(
			UserRepository userRepository,
			BCryptPasswordEncoder passwordEncoder,
			OtpService otpService,
			JwtUtil jwtUtil,
			MessageRepository messageRepository,
			RealtimeEventPublisher realtimeEventPublisher) {
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
		this.otpService = otpService;
		this.jwtUtil = jwtUtil;
		this.messageRepository = messageRepository;
		this.realtimeEventPublisher = realtimeEventPublisher;
	}

	@Override
	public LoginResponse loginUser(LoginRequest request) {
		String email = normalizeEmail(request.getEmail());
		User user = userRepository.findByEmail(email)
				.orElseThrow(() -> new BadRequestException("Invalid email or password"));

		if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
			throw new BadRequestException("Invalid email or password");
		}
		if (!user.isEmailVerified()) {
			throw new BadRequestException("Email not verified");
		}

		String token = jwtUtil.generateToken(
				user.getEmail(),
				user.getId(),
				user.getUsername(),
				user.getCollegeName());
		LoginResponse response = new LoginResponse();
		response.setToken(token);
		return response;
	}

	@Override
	public UserResponse getCurrentUser(String email) {
		User user = userRepository.findByEmail(normalizeEmail(email))
				.orElseThrow(() -> new BadRequestException("User not found"));
		return mapToResponse(user);
	}

	@Override
	public UserResponse updateProfile(String email, UpdateProfileRequest request) {
		User user = userRepository.findByEmail(normalizeEmail(email))
				.orElseThrow(() -> new BadRequestException("User not found"));
		if (!request.getUsername().equals(user.getUsername())
				&& userRepository.existsByUsername(request.getUsername())) {
			throw new DuplicateResourceException("Username already exists");
		}
		user.setName(request.getName());
		user.setUsername(request.getUsername());
		user.setBio(request.getBio());
		user.setMajor(request.getMajor());
		user.setYearOfStudy(request.getYearOfStudy());
		user.setSkills(request.getSkills());
		user.setInterests(request.getInterests());
		user.setUpdatedAt(LocalDateTime.now());
		return mapToResponse(userRepository.save(user));
	}

	@Override
	public void changePassword(String email, ChangePasswordRequest request) {
		User user = userRepository.findByEmail(normalizeEmail(email))
				.orElseThrow(() -> new BadRequestException("User not found"));
		if (!passwordEncoder.matches(request.getOldPassword(), user.getPassword())) {
			throw new BadRequestException("Old password does not match");
		}
		user.setPassword(passwordEncoder.encode(request.getNewPassword()));
		userRepository.save(user);
	}

	@Override
	public void forgotPassword(String email) {
		String normalizedEmail = normalizeEmail(email);
		if (!userRepository.existsByEmail(normalizedEmail)) {
			throw new BadRequestException("User not found");
		}
		otpService.sendOtp(normalizedEmail);
	}

	@Override
	public void resetPassword(ResetPasswordRequest request) {
		String normalizedEmail = normalizeEmail(request.getEmail());
		User user = userRepository.findByEmail(normalizedEmail)
				.orElseThrow(() -> new BadRequestException("User not found"));
		otpService.verifyOtp(normalizedEmail, request.getOtp());
		user.setPassword(passwordEncoder.encode(request.getNewPassword()));
		userRepository.save(user);
	}

	@Override
	public List<UserResponse> getCollegeUsers(String collegeName) {
		return userRepository.findByCollegeName(collegeName).stream()
				.filter(user -> user != null && user.isEmailVerified())
				.map(this::mapToResponse)
				.collect(Collectors.toList());
	}

	@Override
	public UserResponse updateProfilePhoto(String email, String photoUrl) {
		User user = userRepository.findByEmail(normalizeEmail(email))
				.orElseThrow(() -> new BadRequestException("User not found"));
		user.setProfilePhotoUrl(photoUrl);
		user.setUpdatedAt(LocalDateTime.now());
		return mapToResponse(userRepository.save(user));
	}

	@Override
	public MessageResponse sendMessage(String senderEmail, SendMessageRequest request) {
		User sender = userRepository.findByEmail(normalizeEmail(senderEmail))
				.orElseThrow(() -> new BadRequestException("Sender not found"));
		
		Message message = new Message();
		message.setSenderId(sender.getId());
		message.setRecipientId(request.getRecipientId());
		message.setContent(request.getContent());
		
		Message saved = messageRepository.save(message);
		MessageResponse response = mapToMessageResponse(saved);
		
		// Kafka fans the event out to every user-service instance that owns a WebSocket connection.
		realtimeEventPublisher.publishMessage(new MessageEvent(saved.getRecipientId(), response));
		
		return response;
	}

	@Override
	public List<MessageResponse> getConversation(String email, Long otherUserId) {
		User user = userRepository.findByEmail(normalizeEmail(email))
				.orElseThrow(() -> new BadRequestException("User not found"));
		
		return messageRepository.findConversation(user.getId(), otherUserId).stream()
				.map(this::mapToMessageResponse)
				.collect(Collectors.toList());
	}

	@Override
	public List<UserResponse> getContacts(String email) {
		User user = userRepository.findByEmail(normalizeEmail(email))
				.orElseThrow(() -> new BadRequestException("User not found"));
		
		List<Long> contactIds = messageRepository.findContactIds(user.getId());
		return userRepository.findAllById(contactIds).stream()
				.map(this::mapToResponse)
				.collect(Collectors.toList());
	}

	@Override
	@org.springframework.transaction.annotation.Transactional
	public void markAsRead(String readerEmail, Long senderId) {
		User reader = userRepository.findByEmail(normalizeEmail(readerEmail))
				.orElseThrow(() -> new BadRequestException("User not found"));
		// Mark all unread messages FROM senderId TO reader as read
		int updated = messageRepository.markMessagesAsRead(senderId, reader.getId());
		if (updated > 0) {
			// Notify the original sender that their messages were read
			java.util.Map<String, Object> receipt = new java.util.HashMap<>();
			receipt.put("type", "READ_RECEIPT");
			receipt.put("readBy", reader.getId());
			receipt.put("conversationWith", reader.getId());
			realtimeEventPublisher.publishReadReceipt(
					new ReadReceiptEvent(senderId, reader.getId(), reader.getId()));
		}
	}

	private UserResponse mapToResponse(User user) {
		UserResponse r = new UserResponse();
		r.setId(user.getId());
		r.setName(user.getName());
		r.setEmail(user.getEmail());
		r.setUsername(user.getUsername());
		r.setCollegeName(user.getCollegeName());
		r.setEmailVerified(user.isEmailVerified());
		r.setBio(user.getBio());
		r.setMajor(user.getMajor());
		r.setYearOfStudy(user.getYearOfStudy());
		r.setSkills(user.getSkills());
		r.setInterests(user.getInterests());
		r.setProfilePhotoUrl(user.getProfilePhotoUrl());
		r.setFollowerCount(user.getFollowerCount());
		r.setFollowingCount(user.getFollowingCount());
		return r;
	}

	private String normalizeEmail(String email) {
		String normalized = email == null ? "" : email.trim().toLowerCase(java.util.Locale.ROOT);
		if (normalized.isBlank()) {
			throw new BadRequestException("Email is required");
		}
		return normalized;
	}

	private MessageResponse mapToMessageResponse(Message m) {
		MessageResponse r = new MessageResponse();
		r.setId(m.getId());
		r.setSenderId(m.getSenderId());
		r.setRecipientId(m.getRecipientId());
		r.setContent(m.getContent());
		r.setRead(m.isRead());
		r.setTimestamp(m.getTimestamp());
		return r;
	}
}
