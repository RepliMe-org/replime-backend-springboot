package com.replime.chatbot.service;

import com.replime.chat.service.MessageService;
import com.replime.chatbot.dto.ChatbotCategoryResponseDTO;
import com.replime.chatbot.dto.InfluencerMessageClassesDTO;
import com.replime.chatbot.dto.MessageClassResponseDTO;
import com.replime.chatbot.entity.Chatbot;
import com.replime.chatbot.entity.ChatbotCategory;
import com.replime.chatbot.entity.MessageClass;
import com.replime.chatbot.entity.MessageClassType;
import com.replime.chatbot.repo.ChatbotRepo;
import com.replime.chatbot.repo.MessageClassRepo;
import com.replime.shared.exception.ResourceNotFoundException;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MessageClassService {

    @Autowired
    private MessageClassRepo messageClassRepo;

    @Autowired
    private ChatbotRepo chatbotRepo;

    @Autowired
    private MessageService messageService;

    public List<MessageClassResponseDTO> getAllSystemMessageClassesForCategory(
        Long id
    ) {
        List<MessageClass> messageClasses =
            messageClassRepo.findByCategoryIdAndTypeAndIsActiveTrue(
                id,
                MessageClassType.SYSTEM
            );
        return mapToMessageClassResponseDTO(messageClasses);
    }


    public List<MessageClassResponseDTO> getAllMessageClassesByUserChatbot(
        Chatbot chatbot
    ) {
        List<MessageClass> systemCategoryClasses =
            messageClassRepo.findByChatbotsContainingAndType(
                chatbot,
                MessageClassType.SYSTEM
            );
        List<MessageClass> customChatbotClasses =
            messageClassRepo.findByChatbotsContainingAndType(
                chatbot,
                MessageClassType.CUSTOM
            );

        Map<Long, MessageClass> merged = new LinkedHashMap<>();
        for (MessageClass messageClass : systemCategoryClasses) {
            merged.put(messageClass.getId(), messageClass);
        }
        for (MessageClass messageClass : customChatbotClasses) {
            merged.put(messageClass.getId(), messageClass);
        }

        List<MessageClass> messageClasses = new ArrayList<>(merged.values());
        return mapToMessageClassResponseDTO(messageClasses);
    }

    public InfluencerMessageClassesDTO getInfluencerClassificationContext(Chatbot chatbot) {
        ChatbotCategory category = chatbot.getCategory();
        ChatbotCategoryResponseDTO categoryDTO = null;
        if (category != null) {
            categoryDTO = ChatbotCategoryResponseDTO.builder()
                .id(category.getId())
                .name(category.getName())
                .build();
        }

        List<MessageClass> allSystemClasses = category != null ?
            messageClassRepo.findByCategoryIdAndTypeAndIsActiveTrue(category.getId(), MessageClassType.SYSTEM) :
            new ArrayList<>();

        List<MessageClass> pickedSystemClasses = new ArrayList<>();
        List<MessageClass> availableSystemClasses = new ArrayList<>();

        for (MessageClass mc : allSystemClasses) {
            if (mc.getChatbots().contains(chatbot)) {
                pickedSystemClasses.add(mc);
            } else {
                availableSystemClasses.add(mc);
            }
        }

        List<MessageClass> customClasses = messageClassRepo.findByChatbotsContainingAndType(chatbot, MessageClassType.CUSTOM);

        return InfluencerMessageClassesDTO.builder()
            .category(categoryDTO)
            .pickedClasses(mapToMessageClassResponseDTO(pickedSystemClasses))
            .customClasses(mapToMessageClassResponseDTO(customClasses))
            .availableClasses(mapToMessageClassResponseDTO(availableSystemClasses))
            .build();
    }

    public List<MessageClassResponseDTO> createMessageClassForCategory(
        ChatbotCategory category,
        List<String> messageClassesNames
    ) {
        for (String messageClassName : messageClassesNames) {
            if (messageClassRepo.existsByCategoryIdAndName(
                category.getId(), messageClassName
            )) {
                throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Message class name already exists in this category: " + messageClassName
                );
            }
        }
        for (String messageClassName : messageClassesNames) {
            MessageClass newMessageClass = MessageClass.builder()
                    .name(messageClassName)
                    .category(category)
                    .type(MessageClassType.SYSTEM)
                    .build();
            messageClassRepo.save(newMessageClass);
        }
        return getAllSystemMessageClassesForCategory(category.getId());
    }

    public List<MessageClassResponseDTO> assignClassesToChatbot(
        List<Long> messageClassIds,
        Chatbot chatbot
    ) {
        List<MessageClass> messageClasses = messageClassRepo.findByIdIn(
            messageClassIds
        );
        for (MessageClass messageClass : messageClasses) {
             if (!messageClass.getChatbots().contains(chatbot)) {
                messageClass.getChatbots().add(chatbot);
                messageClassRepo.save(messageClass);
            }
        }
        chatbot.getMessageClasses().addAll(messageClasses);

        chatbotRepo.save(chatbot);

        return mapToMessageClassResponseDTO(messageClasses);
    }

    public void createCustomMessageClassesForChatbot(
            Chatbot chatbot, List<String> messageClassesNames
    ){
        for(String messageClassName : messageClassesNames) {

            MessageClass newMessageClass = MessageClass.builder()
                    .name(messageClassName)
                    .category(chatbot.getCategory())
                    .type(MessageClassType.CUSTOM)
                    .chatbots(new HashSet<>(List.of(chatbot)))
                    .build();
            MessageClass savedMessageClass = messageClassRepo.save(newMessageClass);
            chatbot.getMessageClasses().add(savedMessageClass);
        }
        chatbotRepo.save(chatbot);
    }

    public void removeMessageClassFromChatbot(Long messageClassId, Chatbot chatbot) {
        MessageClass messageClass = messageClassRepo.findById(messageClassId)
            .orElseThrow(() -> new ResourceNotFoundException(
                "Message class not found with id: " + messageClassId
            ));
        if (messageClass.getType() == MessageClassType.SYSTEM) {
            chatbot.getMessageClasses().remove(messageClass);
            messageClass.getChatbots().remove(chatbot);
            messageClassRepo.save(messageClass);
        }else { // CUSTOM message class, delete it entirely
            chatbot.getMessageClasses().remove(messageClass);
            if (messageService.existsByMessageClassId(messageClass.getId())){
                messageClass.setActive(false);
                messageClassRepo.save(messageClass);
            }else{
                messageClassRepo.delete(messageClass);
            }
        }
         chatbotRepo.save(chatbot);
    }

    public void deleteAllMessageClassesByCategory(Long id) {
        List<MessageClass> messageClasses = messageClassRepo.findByCategoryId(id);
        for (MessageClass messageClass : messageClasses) {
            if (messageService.existsByMessageClassId(messageClass.getId())){
                messageClass.setActive(false);
                messageClassRepo.save(messageClass);
            }else{
                for (Chatbot chatbot : messageClass.getChatbots()) {
                    chatbot.getMessageClasses().remove(messageClass);
                    chatbotRepo.save(chatbot);
                }
                messageClass.getChatbots().clear();
                messageClassRepo.delete(messageClass);
            }

        }
    }

    public void deleteMessageClassFromCategory(Long classId) {
        MessageClass messageClass = messageClassRepo.findById(classId)
            .orElseThrow(() -> new ResourceNotFoundException("Message class not found with id: " + classId));
        if (messageService.existsByMessageClassId(messageClass.getId())){
            messageClass.setActive(false);
            messageClassRepo.save(messageClass);
        }else{
            for (Chatbot chatbot : messageClass.getChatbots()) {
                chatbot.getMessageClasses().remove(messageClass);
                chatbotRepo.save(chatbot);
            }
            messageClass.getChatbots().clear();
            messageClassRepo.delete(messageClass);
        }
    }

    private List<MessageClassResponseDTO> mapToMessageClassResponseDTO(
            List<MessageClass> messageClasses
    ) {
        List<MessageClassResponseDTO> messageClassResponseDTOS =
                new ArrayList<>();
        for (MessageClass messageClass : messageClasses) {
            MessageClassResponseDTO messageClassResponseDTO =
                    MessageClassResponseDTO.builder()
                            .id(messageClass.getId())
                            .name(messageClass.getName())
                            .build();
            messageClassResponseDTOS.add(messageClassResponseDTO);
        }
        return messageClassResponseDTOS;
    }

    public MessageClass getMessageClassById(Long messageClassId) {
        return messageClassRepo.findById(messageClassId)
                .orElseThrow(() -> new ResourceNotFoundException("Message class not found with id: " + messageClassId));
    }

    public boolean isMessageClassIdValidForChatbot(Long messageClassId, Chatbot chatbot) {
        MessageClass messageClass = messageClassRepo.findById(messageClassId)
                .orElseThrow(() -> new ResourceNotFoundException("Message class not found with id: " + messageClassId));
        return messageClass.getCategory() == chatbot.getCategory();
    }
}
