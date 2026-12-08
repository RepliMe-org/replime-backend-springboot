package com.replime.chatbot.dto;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Builder
public class MessageClassResponseDTO {
    private Long id;
    private String name;
}
