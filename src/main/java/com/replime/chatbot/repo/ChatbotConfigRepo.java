package com.replime.chatbot.repo;

import com.replime.chatbot.entity.ChatbotConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ChatbotConfigRepo extends JpaRepository<ChatbotConfig,Long> {
}
