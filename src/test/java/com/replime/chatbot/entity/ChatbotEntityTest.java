package com.replime.chatbot.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatbotEntityTest {

    @Test
    void chatbotAndMessageClassBuildersDefaultCollections() {
        Chatbot chatbot = Chatbot.builder()
                .status(ChatbotStatus.CONFIGURING)
                .build();
        MessageClass messageClass = MessageClass.builder()
                .name("General")
                .build();

        assertNotNull(chatbot.getMessageClasses());
        assertNotNull(chatbot.getTrainingSources());
        assertTrue(chatbot.getMessageClasses().isEmpty());
        assertTrue(chatbot.getTrainingSources().isEmpty());
        assertTrue(messageClass.isActive());
        assertNotNull(messageClass.getChatbots());
    }
}
