package com.example.demo;

import java.io.IOException;
import java.security.Principal;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import tools.jackson.databind.ObjectMapper;

/**
 * Manages authenticated per-user WebSocket sessions for live chat delivery.
 */
@Component
public class ChatWebSocketHandler extends TextWebSocketHandler {

	private static final Logger logger = LoggerFactory.getLogger(ChatWebSocketHandler.class);
	private static final int SEND_TIME_LIMIT_MS = 5000;
	private static final int BUFFER_SIZE_LIMIT_BYTES = 64 * 1024;
	private static final String PONG_PAYLOAD = "{\"type\":\"pong\"}";

	private final ObjectMapper objectMapper;
	private final Map<String, Map<String, WebSocketSession>> sessionsByPhone = new ConcurrentHashMap<>();

	public ChatWebSocketHandler(ObjectMapper objectMapper) {
		this.objectMapper = objectMapper;
	}

	@Override
	public void afterConnectionEstablished(WebSocketSession session) throws Exception {
		Principal principal = session.getPrincipal();
		if (principal == null) {
			session.close(CloseStatus.POLICY_VIOLATION);
			return;
		}
		WebSocketSession concurrentSession = new ConcurrentWebSocketSessionDecorator(
				session, SEND_TIME_LIMIT_MS, BUFFER_SIZE_LIMIT_BYTES);
		sessionsByPhone
				.computeIfAbsent(principal.getName(), ignored -> new ConcurrentHashMap<>())
				.put(session.getId(), concurrentSession);
	}

	@Override
	protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
		if (session.getPrincipal() == null) {
			session.close(CloseStatus.POLICY_VIOLATION);
			return;
		}
		if (message.getPayload().contains("ping")) {
			sendRaw(session.getPrincipal().getName(), session.getId(), PONG_PAYLOAD);
		}
	}

	@Override
	public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
		removeSession(session);
	}

	@Override
	public void handleTransportError(WebSocketSession session, Throwable exception) {
		removeSession(session);
	}

	public void sendToUser(String phoneNumber, Object payload) {
		Map<String, WebSocketSession> userSessions = sessionsByPhone.get(phoneNumber);
		if (userSessions == null || userSessions.isEmpty()) {
			return;
		}
		String json = objectMapper.writeValueAsString(payload);
		for (String sessionId : userSessions.keySet()) {
			sendRaw(phoneNumber, sessionId, json);
		}
	}

	public void broadcastExcept(String excludedPhoneNumber, Object payload) {
		if (sessionsByPhone.isEmpty()) {
			return;
		}
		String json = objectMapper.writeValueAsString(payload);
		for (Map.Entry<String, Map<String, WebSocketSession>> entry : sessionsByPhone.entrySet()) {
			String phoneNumber = entry.getKey();
			if (phoneNumber.equals(excludedPhoneNumber)) {
				continue;
			}
			for (String sessionId : entry.getValue().keySet()) {
				sendRaw(phoneNumber, sessionId, json);
			}
		}
	}

	private void sendRaw(String phoneNumber, String sessionId, String json) {
		Map<String, WebSocketSession> userSessions = sessionsByPhone.get(phoneNumber);
		if (userSessions == null) {
			return;
		}
		WebSocketSession target = userSessions.get(sessionId);
		if (target == null || !target.isOpen()) {
			removeSessionByKey(phoneNumber, sessionId);
			return;
		}
		try {
			target.sendMessage(new TextMessage(json));
		} catch (IOException | IllegalStateException ex) {
			logger.debug("Removing closed WebSocket session {} for {}: {}", sessionId, phoneNumber, ex.getMessage());
			removeSessionByKey(phoneNumber, sessionId);
		}
	}

	private void removeSession(WebSocketSession session) {
		Principal principal = session.getPrincipal();
		if (principal != null) {
			removeSessionByKey(principal.getName(), session.getId());
			return;
		}
		for (String phoneNumber : sessionsByPhone.keySet()) {
			removeSessionByKey(phoneNumber, session.getId());
		}
	}

	private void removeSessionByKey(String phoneNumber, String sessionId) {
		sessionsByPhone.computeIfPresent(phoneNumber, (key, userSessions) -> {
			userSessions.remove(sessionId);
			return userSessions.isEmpty() ? null : userSessions;
		});
	}
}
