package com.replime.chat.service;

import com.replime.chat.dto.MessageDto;
import com.replime.chat.entity.ChatSession;
import com.replime.chat.entity.Message;
import com.replime.chat.entity.MessageSender;
import com.replime.chat.repo.MessageRepo;
import com.replime.chatbot.entity.MessageClass;
import com.replime.chatbot.repo.MessageClassRepo;
import com.replime.shared.exception.InvalidClassificationException;
import com.replime.shared.exception.ResourceNotFoundException;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class MessageService {

    @Autowired
    private MessageRepo messageRepo;
    @Autowired
    private MessageClassRepo messageClassRepo;

    public boolean existsByMessageClassId(Long messageClassId) {
        List<Message> messages = messageRepo.findByMessageClassId(messageClassId);
        return !messages.isEmpty();
    }

    public Message createMessage(ChatSession chatSession, String userMessage, MessageSender messageSender) {
        Message message = Message.builder()
                .content(userMessage)
                .session(chatSession)
                .sender(messageSender)
                .build();
        return messageRepo.saveAndFlush(message);
    }

    public Message getMessage(Long messageId) {
        return messageRepo.findById(messageId)
                .orElseThrow(() -> new EntityNotFoundException("Message with id " + messageId + " not found"));
    }

    public Message saveMessage(Message message) {
        return messageRepo.saveAndFlush(message);
    }

    public MessageDto classifyMessage(Long messageId, Long messageClassId) {
        Message message = getMessage(messageId);
        if (message.getMessageClass() != null) {
            throw new InvalidClassificationException("Message is already classified");
        }

        if (message.getSender() != MessageSender.USER) {
            throw new InvalidClassificationException("Only user messages can be classified");
        }

        MessageClass messageClass = messageClassRepo.findById(messageClassId)
                .orElseThrow(() -> new ResourceNotFoundException("Message class not found with id: " + messageClassId));
        
        if (!message.getSession().getChatbot().getMessageClasses().contains(messageClass)) {
            throw new InvalidClassificationException("Message class does not belong to the chatbot handling this session");
        }

        message.setMessageClass(messageClass);
        messageRepo.save(message);

        return MessageDto.builder()
                .id(message.getId())
                .message(message.getContent())
                .sender(message.getSender())
                .sentAt(message.getSentAt())
                .messageStatus(message.getStatus())
                .messageClass(messageClass.getName())
                .build();
    }
}
