package com.example.demo;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

	@Query("""
			select message from ChatMessage message
			join fetch message.sender
			join fetch message.recipient
			where (message.sender = :first and message.recipient = :second)
			   or (message.sender = :second and message.recipient = :first)
			order by message.id desc
			""")
	List<ChatMessage> findConversation(@Param("first") AppUser first, @Param("second") AppUser second,
			Pageable pageable);

	@Query("""
			select message from ChatMessage message
			join fetch message.sender
			join fetch message.recipient
			where message.id > :afterId
			  and ((message.sender = :first and message.recipient = :second)
			   or (message.sender = :second and message.recipient = :first))
			order by message.id asc
			""")
	List<ChatMessage> findConversationAfter(@Param("first") AppUser first, @Param("second") AppUser second,
			@Param("afterId") Long afterId);
}
