package com.replime.chatbot.dto;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Builder
public class ChatbotCategoryResponseDTO {
    private Long id;
    private String name;
    private Integer chatbotCount;
}
