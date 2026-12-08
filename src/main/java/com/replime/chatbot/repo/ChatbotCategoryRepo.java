package com.replime.chatbot.repo;

import com.replime.chatbot.entity.ChatbotCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ChatbotCategoryRepo extends JpaRepository<ChatbotCategory, Long> {
	boolean existsByName(String name);
	List<ChatbotCategory> findByIsDeletedFalse();
}
