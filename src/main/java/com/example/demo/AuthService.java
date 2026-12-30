package com.example.demo;

import java.security.SecureRandom;
import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

	private static final Logger logger = LoggerFactory.getLogger(AuthService.class);
	private static final SecureRandom RANDOM = new SecureRandom();

	private final AppUserRepository users;
	private final PasswordResetCodeRepository resetCodes;
	private final PasswordEncoder passwordEncoder;
	private final boolean logResetCodes;

	public AuthService(AppUserRepository users, PasswordResetCodeRepository resetCodes, PasswordEncoder passwordEncoder,
			@Value("${app.reset-code.log-code:true}") boolean logResetCodes) {
		this.users = users;
		this.resetCodes = resetCodes;
		this.passwordEncoder = passwordEncoder;
		this.logResetCodes = logResetCodes;
	}

	@Transactional
	public boolean register(String displayName, String phoneNumber, String password) {
		if (users.existsByPhoneNumber(phoneNumber)) {
			return false;
		}
		users.save(new AppUser(displayName.trim(), phoneNumber, passwordEncoder.encode(password)));
		return true;
	}

	@Transactional
	public void requestPasswordReset(String phoneNumber) {
		if (!users.existsByPhoneNumber(phoneNumber)) {
			return;
		}
		String code = String.format("%06d", RANDOM.nextInt(1_000_000));
		resetCodes.save(new PasswordResetCode(phoneNumber, passwordEncoder.encode(code), LocalDateTime.now().plusMinutes(10)));
		if (logResetCodes) {
			logger.warn("Development password-reset code for {}: {}", phoneNumber, code);
		}
	}

	@Transactional
	public boolean resetPassword(String phoneNumber, String code, String newPassword) {
		PasswordResetCode resetCode = resetCodes.findById(phoneNumber).orElse(null);
		if (resetCode == null) {
			return false;
		}
		if (LocalDateTime.now().isAfter(resetCode.getExpiresAt()) || resetCode.getAttempts() >= 5) {
			resetCodes.delete(resetCode);
			return false;
		}
		if (!passwordEncoder.matches(code, resetCode.getCodeHash())) {
			resetCode.incrementAttempts();
			return false;
		}
		AppUser user = users.findByPhoneNumber(phoneNumber).orElse(null);
		if (user == null) {
			return false;
		}
		user.setPassword(passwordEncoder.encode(newPassword));
		resetCodes.delete(resetCode);
		return true;
	}
}
