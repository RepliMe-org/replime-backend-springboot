package com.replime.chat.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatEntityTest {

    @Test
    void chatSessionPrePersistSetsStartedAndLastMessageTimes() {
        ChatSession session = ChatSession.builder().build();

        session.onCreate();

        assertNotNull(session.getStartedAt());
        assertNotNull(session.getLastMessageAt());
    }

    @Test
    void chatSessionBuilderDefaultsStatusAndMessages() {
        ChatSession session = ChatSession.builder().build();

        assertEquals(ChatSessionStatus.ACTIVE, session.getStatus());
        assertNotNull(session.getMessages());
        assertTrue(session.getMessages().isEmpty());
    }

    @Test
    void messagePrePersistSetsSentAtAndDefaultsCollections() {
        Message message = Message.builder().build();

        message.onCreate();

        assertEquals(MessageStatus.SENT, message.getStatus());
        assertNotNull(message.getSentAt());
        assertNotNull(message.getSources());
        assertTrue(message.getSources().isEmpty());
    }
}
