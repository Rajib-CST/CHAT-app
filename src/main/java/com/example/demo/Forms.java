package com.example.demo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class Forms {

	private Forms() {
	}

	public static class PhoneForm {
		@NotBlank
		@Pattern(regexp = "^\\+?[1-9]\\d{7,14}$", message = "Enter a valid international phone number.")
		private String phoneNumber;

		public String getPhoneNumber() {
			return phoneNumber;
		}

		public void setPhoneNumber(String phoneNumber) {
			this.phoneNumber = phoneNumber;
		}
	}

	public static class SignupForm extends PhoneForm {
		@NotBlank
		@Size(max = 80)
		private String displayName;

		@NotBlank
		@Size(min = 8, max = 72, message = "Use a password between 8 and 72 characters.")
		private String password;

		public String getDisplayName() {
			return displayName;
		}

		public void setDisplayName(String displayName) {
			this.displayName = displayName;
		}

		public String getPassword() {
			return password;
		}

		public void setPassword(String password) {
			this.password = password;
		}
	}

	public static class ResetPasswordForm extends PhoneForm {
		@NotBlank
		@Pattern(regexp = "\\d{6}", message = "Enter the 6-digit reset code.")
		private String code;

		@NotBlank
		@Size(min = 8, max = 72, message = "Use a password between 8 and 72 characters.")
		private String newPassword;

		@NotBlank
		private String confirmPassword;

		public String getCode() {
			return code;
		}

		public void setCode(String code) {
			this.code = code;
		}

		public String getNewPassword() {
			return newPassword;
		}

		public void setNewPassword(String newPassword) {
			this.newPassword = newPassword;
		}

		public String getConfirmPassword() {
			return confirmPassword;
		}

		public void setConfirmPassword(String confirmPassword) {
			this.confirmPassword = confirmPassword;
		}
	}

	public static class SendMessageForm {
		@NotBlank
		private String recipientPhoneNumber;

		@NotBlank
		@Size(max = 2000)
		private String content;

		public String getRecipientPhoneNumber() {
			return recipientPhoneNumber;
		}

		public void setRecipientPhoneNumber(String recipientPhoneNumber) {
			this.recipientPhoneNumber = recipientPhoneNumber;
		}

		public String getContent() {
			return content;
		}

		public void setContent(String content) {
			this.content = content;
		}
	}
}
