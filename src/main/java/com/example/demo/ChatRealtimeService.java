package com.example.demo;

import java.time.format.DateTimeFormatter;

import org.springframework.stereotype.Service;

/**
 * Formats chat API/realtime payloads and pushes live message and contact events
 * to connected WebSocket sessions.
 */
@Service
public class ChatRealtimeService {

	private static final DateTimeFormatter MESSAGE_TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

	private final ChatWebSocketHandler webSocketHandler;

	public ChatRealtimeService(ChatWebSocketHandler webSocketHandler) {
		this.webSocketHandler = webSocketHandler;
	}

	public MessageResponse toMessageResponse(ChatMessage message, AppUser viewer) {
		return new MessageResponse(
				message.getId(),
				message.getContent(),
				message.getSentAt().format(MESSAGE_TIME_FORMAT),
				message.getSender().getPhoneNumber(),
				message.getRecipient().getPhoneNumber(),
				message.getSender().getId().equals(viewer.getId()));
	}

	public ContactSummary toContactSummary(AppUser user) {
		return new ContactSummary(user.getDisplayName(), user.getPhoneNumber());
	}

	public void broadcastMessage(ChatMessage message) {
		AppUser sender = message.getSender();
		AppUser recipient = message.getRecipient();
		webSocketHandler.sendToUser(
				sender.getPhoneNumber(),
				new MessageEvent("message", toMessageResponse(message, sender)));
		webSocketHandler.sendToUser(
				recipient.getPhoneNumber(),
				new MessageEvent("message", toMessageResponse(message, recipient)));
	}

	public void broadcastContactJoined(AppUser newUser) {
		webSocketHandler.broadcastExcept(
				newUser.getPhoneNumber(),
				new ContactEvent("contact_joined", toContactSummary(newUser)));
	}

	public record MessageResponse(Long id, String content, String sentAt, String senderPhoneNumber,
			String recipientPhoneNumber, boolean mine) {
	}

	public record ContactSummary(String displayName, String phoneNumber) {
	}

	public record ApiError(String error) {
	}

	private record MessageEvent(String type, MessageResponse message) {
	}

	private record ContactEvent(String type, ContactSummary contact) {
	}
}
