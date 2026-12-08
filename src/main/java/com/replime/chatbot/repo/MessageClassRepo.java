package com.replime.chatbot.repo;

import com.replime.chatbot.entity.Chatbot;
import com.replime.chatbot.entity.MessageClass;
import com.replime.chatbot.entity.MessageClassType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface MessageClassRepo extends JpaRepository<MessageClass, Long> {
    List<MessageClass> findByCategoryIdAndType(Long categoryId, MessageClassType type);
    List<MessageClass> findByCategoryIdAndTypeAndIsActiveTrue(Long categoryId, MessageClassType type);
    List<MessageClass> findByChatbotsContaining(Chatbot chatbot);
    List<MessageClass> findByChatbotsContainingAndType(Chatbot chatbot, MessageClassType type);

    List<MessageClass> findByIdIn(List<Long> messageClassIds);

    boolean existsByCategoryIdAndName(Long id, String name);

    List<MessageClass> findByCategoryId(Long id);

    MessageClass getMessageClassById(Long id);
}
