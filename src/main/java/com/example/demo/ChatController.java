package com.example.demo;

import java.security.Principal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.validation.Valid;

@Controller
public class ChatController {

	private final AppUserRepository users;
	private final ChatMessageRepository messages;
	private final AuthService authService;
	private final ChatRealtimeService realtimeService;

	public ChatController(AppUserRepository users, ChatMessageRepository messages, AuthService authService,
			ChatRealtimeService realtimeService) {
		this.users = users;
		this.messages = messages;
		this.authService = authService;
		this.realtimeService = realtimeService;
	}

	@GetMapping("/")
	public String home() {
		return "index";
	}

	@GetMapping("/signin")
	public String signin() {
		return "signin";
	}

	@GetMapping("/signup")
	public String signup(Model model) {
		model.addAttribute("signupForm", new Forms.SignupForm());
		return "signup";
	}

	@PostMapping("/signup")
	public String register(@Valid @ModelAttribute("signupForm") Forms.SignupForm form, BindingResult result) {
		if (users.existsByPhoneNumber(form.getPhoneNumber())) {
			result.rejectValue("phoneNumber", "duplicate", "An account with this phone number already exists.");
		}
		if (result.hasErrors()) {
			return "signup";
		}
		authService.register(form.getDisplayName(), form.getPhoneNumber(), form.getPassword());
		users.findByPhoneNumber(form.getPhoneNumber()).ifPresent(realtimeService::broadcastContactJoined);
		return "redirect:/signin?registered";
	}

	@GetMapping("/forgot-password")
	public String forgotPassword(Model model) {
		model.addAttribute("phoneForm", new Forms.PhoneForm());
		return "forgot-password";
	}

	@PostMapping("/forgot-password")
	public String requestReset(@Valid @ModelAttribute("phoneForm") Forms.PhoneForm form, BindingResult result,
			RedirectAttributes redirectAttributes) {
		if (result.hasErrors()) {
			return "forgot-password";
		}
		authService.requestPasswordReset(form.getPhoneNumber());
		redirectAttributes.addFlashAttribute("notice",
				"If an account exists for that number, a reset code has been issued.");
		return "redirect:/reset-password";
	}

	@GetMapping("/reset-password")
	public String resetPassword(Model model) {
		model.addAttribute("resetForm", new Forms.ResetPasswordForm());
		return "reset-password";
	}

	@PostMapping("/reset-password")
	public String resetPassword(@Valid @ModelAttribute("resetForm") Forms.ResetPasswordForm form,
			BindingResult result, Model model) {
		if (!Objects.equals(form.getNewPassword(), form.getConfirmPassword())) {
			result.rejectValue("confirmPassword", "mismatch", "Passwords do not match.");
		}
		if (result.hasErrors()) {
			return "reset-password";
		}
		if (!authService.resetPassword(form.getPhoneNumber(), form.getCode(), form.getNewPassword())) {
			model.addAttribute("resetError", "That code is invalid or expired. Request a new one and try again.");
			return "reset-password";
		}
		return "redirect:/signin?reset";
	}

	@GetMapping("/chat")
	public String chat(@RequestParam(required = false) String with, Principal principal, Model model) {
		String normalizedWith = normalizePhoneParam(with);
		AppUser currentUser = users.findByPhoneNumber(principal.getName()).orElseThrow();
		List<AppUser> contacts = users.findAllByPhoneNumberNotOrderByDisplayNameAsc(currentUser.getPhoneNumber());
		AppUser selectedContact = contacts.stream()
				.filter(contact -> contact.getPhoneNumber().equals(normalizedWith))
				.findFirst()
				.orElse(contacts.isEmpty() ? null : contacts.get(0));
		List<ChatMessage> conversation = selectedContact == null
				? List.of()
				: new ArrayList<>(messages.findConversation(currentUser, selectedContact, PageRequest.of(0, 100)));
		Collections.reverse(conversation);
		model.addAttribute("currentUser", currentUser);
		model.addAttribute("contacts", contacts);
		model.addAttribute("selectedContact", selectedContact);
		model.addAttribute("conversation", conversation);
		model.addAttribute("lastMessageId",
				conversation.isEmpty() ? 0L : conversation.get(conversation.size() - 1).getId());
		Forms.SendMessageForm messageForm = new Forms.SendMessageForm();
		if (selectedContact != null) {
			messageForm.setRecipientPhoneNumber(selectedContact.getPhoneNumber());
		}
		model.addAttribute("messageForm", messageForm);
		return "chat";
	}

	@GetMapping("/chat/api/contacts")
	@ResponseBody
	public ResponseEntity<?> getContacts(
			@RequestHeader(value = "X-Chat-User", required = false) String expectedUser,
			Principal principal) {
		ResponseEntity<?> mismatch = validateExpectedUser(expectedUser, principal);
		if (mismatch != null) {
			return mismatch;
		}
		List<ChatRealtimeService.ContactSummary> contacts = users
				.findAllByPhoneNumberNotOrderByDisplayNameAsc(principal.getName())
				.stream()
				.map(realtimeService::toContactSummary)
				.toList();
		return ResponseEntity.ok(contacts);
	}

	@GetMapping("/chat/api/messages")
	@ResponseBody
	public ResponseEntity<?> getNewMessages(@RequestParam String with, @RequestParam(defaultValue = "0") long after,
			@RequestHeader(value = "X-Chat-User", required = false) String expectedUser,
			Principal principal) {
		ResponseEntity<?> mismatch = validateExpectedUser(expectedUser, principal);
		if (mismatch != null) {
			return mismatch;
		}
		if (after < 0) {
			return ResponseEntity.badRequest().body(new ChatRealtimeService.ApiError("Invalid message cursor."));
		}
		AppUser currentUser = users.findByPhoneNumber(principal.getName()).orElseThrow();
		AppUser contact = users.findByPhoneNumber(normalizePhoneParam(with)).orElse(null);
		if (contact == null || contact.getId().equals(currentUser.getId())) {
			return ResponseEntity.status(HttpStatus.NOT_FOUND)
					.body(new ChatRealtimeService.ApiError("Choose a valid contact."));
		}
		List<ChatRealtimeService.MessageResponse> response = messages
				.findConversationAfter(currentUser, contact, after)
				.stream()
				.map(message -> realtimeService.toMessageResponse(message, currentUser))
				.toList();
		return ResponseEntity.ok(response);
	}

	@PostMapping("/chat/api/messages")
	@ResponseBody
	public ResponseEntity<?> sendMessageApi(@Valid @ModelAttribute("messageForm") Forms.SendMessageForm form,
			BindingResult result,
			@RequestHeader(value = "X-Chat-User", required = false) String expectedUser,
			Principal principal) {
		ResponseEntity<?> mismatch = validateExpectedUser(expectedUser, principal);
		if (mismatch != null) {
			return mismatch;
		}
		if (result.hasErrors()) {
			return ResponseEntity.badRequest()
					.body(new ChatRealtimeService.ApiError("Messages must contain 1 to 2,000 characters."));
		}
		AppUser sender = users.findByPhoneNumber(principal.getName()).orElseThrow();
		AppUser recipient = users.findByPhoneNumber(normalizePhoneParam(form.getRecipientPhoneNumber())).orElse(null);
		if (recipient == null || recipient.getId().equals(sender.getId())) {
			return ResponseEntity.status(HttpStatus.NOT_FOUND)
					.body(new ChatRealtimeService.ApiError("Choose a valid contact."));
		}
		ChatMessage message = saveAndBroadcast(sender, recipient, form.getContent());
		return ResponseEntity.ok(realtimeService.toMessageResponse(message, sender));
	}

	@PostMapping("/chat/send")
	public String sendMessage(@Valid @ModelAttribute("messageForm") Forms.SendMessageForm form,
			BindingResult result, Principal principal, RedirectAttributes redirectAttributes) {
		if (result.hasErrors()) {
			redirectAttributes.addFlashAttribute("chatError", "Messages must contain 1 to 2,000 characters.");
			redirectAttributes.addAttribute("with", form.getRecipientPhoneNumber());
			return "redirect:/chat";
		}
		AppUser sender = users.findByPhoneNumber(principal.getName()).orElseThrow();
		AppUser recipient = users.findByPhoneNumber(normalizePhoneParam(form.getRecipientPhoneNumber())).orElse(null);
		if (recipient == null || recipient.getId().equals(sender.getId())) {
			redirectAttributes.addFlashAttribute("chatError", "Choose a valid contact.");
			return "redirect:/chat";
		}
		saveAndBroadcast(sender, recipient, form.getContent());
		redirectAttributes.addAttribute("with", recipient.getPhoneNumber());
		return "redirect:/chat";
	}

	private ChatMessage saveAndBroadcast(AppUser sender, AppUser recipient, String content) {
		ChatMessage message = messages.save(new ChatMessage(sender, recipient, content.trim()));
		realtimeService.broadcastMessage(message);
		return message;
	}

	private ResponseEntity<?> validateExpectedUser(String expectedUser, Principal principal) {
		if (expectedUser != null && !expectedUser.isBlank() && !expectedUser.equals(principal.getName())) {
			return ResponseEntity.status(HttpStatus.CONFLICT).body(new ChatRealtimeService.ApiError(
					"This browser signed in as a different account. Reload this page, or open an Incognito/Private window to chat between two accounts."));
		}
		return null;
	}

	private static String normalizePhoneParam(String phone) {
		if (phone == null) {
			return null;
		}
		String trimmed = phone.trim();
		if (phone.startsWith(" ") && !trimmed.isEmpty() && !trimmed.startsWith("+")) {
			return "+" + trimmed;
		}
		return trimmed;
	}
}
