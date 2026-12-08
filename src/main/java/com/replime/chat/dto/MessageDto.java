package com.replime.chat.dto;

import com.replime.chat.entity.MessageSender;
import com.replime.chat.entity.MessageStatus;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

@Builder
@Getter
@Setter
public class MessageDto {
    private Long id;
    private String message;
    private MessageSender sender;
    private LocalDateTime sentAt;
    private MessageStatus messageStatus;
    private String messageClass;
    private List<MessageSourceDto> sources;
}
