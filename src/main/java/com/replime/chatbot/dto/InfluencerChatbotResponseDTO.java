package com.replime.chatbot.dto;

import com.replime.chatbot.entity.ChatbotStatus;
import com.replime.chatbot.entity.Formality;
import com.replime.chatbot.entity.Tone;
import com.replime.chatbot.entity.Verbosity;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Setter
@Builder
public class InfluencerChatbotResponseDTO {

    private ChatbotInfo chatbotInfo;
    private ConfigInfo configInfo;

    @Getter
    @Setter
    @Builder
    public static class ChatbotInfo {
        private UUID id;
        private String influencerUsername;
        private ChatbotStatus status;
        private boolean isPublic;
        private LocalDateTime createdAt;
    }

    @Getter
    @Setter
    @Builder
    public static class ConfigInfo {
        private Long configId;
        private String chatbotName;
        private String chatbotDescription;
        private String greetingMessage;
        private String avatarUrl;
        private boolean talkLikeMe;
        private Tone tone;
        private Verbosity verbosity;
        private Formality formality;
        private LocalDateTime configCreatedAt;
    }
}
