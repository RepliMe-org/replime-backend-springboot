package com.replime.chatbot.dto;

import com.replime.chatbot.entity.Formality;
import com.replime.chatbot.entity.Tone;
import com.replime.chatbot.entity.Verbosity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatbotConfigResponseDTO {
    private Long id;
    private String name;
    private String description;
    private String greetingMessage;
    private boolean talkLikeMe;
    private Tone tone;
    private Verbosity verbosity;
    private Formality formality;
    private boolean fetchChannel;
    private String avatarUrl;
    private LocalDateTime createdAt;
}
