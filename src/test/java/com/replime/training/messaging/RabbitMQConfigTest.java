package com.replime.training.messaging;

import com.replime.ai.dto.VideoIndexMessage;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RabbitMQConfigTest {

    @Test
    void videoIndexMessageKeepsLegacyTypeIdHeader() {
        JacksonJsonMessageConverter converter = new RabbitMQConfig().messageConverter();

        Message message = converter.toMessage(VideoIndexMessage.builder().build(), new MessageProperties());

        assertEquals("com.example.demo.dtos.internal.VideoIndexMessage",
                message.getMessageProperties().getHeaders().get("__TypeId__"));
    }
}
