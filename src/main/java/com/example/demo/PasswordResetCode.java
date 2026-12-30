package com.example.demo;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "password_reset_codes")
public class PasswordResetCode {

	@Id
	@Column(length = 16)
	private String phoneNumber;

	@Column(nullable = false)
	private String codeHash;

	@Column(nullable = false)
	private LocalDateTime expiresAt;

	@Column(nullable = false)
	private int attempts;

	protected PasswordResetCode() {
	}

	public PasswordResetCode(String phoneNumber, String codeHash, LocalDateTime expiresAt) {
		this.phoneNumber = phoneNumber;
		this.codeHash = codeHash;
		this.expiresAt = expiresAt;
	}

	public String getCodeHash() {
		return codeHash;
	}

	public LocalDateTime getExpiresAt() {
		return expiresAt;
	}

	public int getAttempts() {
		return attempts;
	}

	public void incrementAttempts() {
		attempts++;
	}
}
