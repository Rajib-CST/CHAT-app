package com.example.demo;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "chat_messages")
public class ChatMessage {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	private AppUser sender;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	private AppUser recipient;

	@Column(nullable = false, length = 2000)
	private String content;

	@Column(nullable = false)
	private LocalDateTime sentAt;

	protected ChatMessage() {
	}

	public ChatMessage(AppUser sender, AppUser recipient, String content) {
		this.sender = sender;
		this.recipient = recipient;
		this.content = content;
	}

	@PrePersist
	void setSentAt() {
		if (sentAt == null) {
			sentAt = LocalDateTime.now();
		}
	}

	public AppUser getSender() {
		return sender;
	}

	public AppUser getRecipient() {
		return recipient;
	}

	public Long getId() {
		return id;
	}

	public String getContent() {
		return content;
	}

	public LocalDateTime getSentAt() {
		return sentAt;
	}
}
