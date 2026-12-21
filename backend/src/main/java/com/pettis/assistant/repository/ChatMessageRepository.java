// The AI chat history of one user.
// Feature: AI Pet Assistant.
package com.pettis.assistant.repository;

import com.pettis.assistant.model.ChatMessage;
import com.pettis.auth.model.User;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    /** Newest first; the service reverses it for display. */
    List<ChatMessage> findTop50ByUserOrderByIdDesc(User user);

    /** Newest first; used to build the conversation context sent to Gemini. */
    List<ChatMessage> findTop10ByUserOrderByIdDesc(User user);

    @Transactional
    @Modifying
    @Query("delete from ChatMessage m where m.user = :user")
    int deleteAllByUser(@Param("user") User user);
}
