package com.replime.chatbot.dto;

import lombok.Getter;
import lombok.Setter;
import com.replime.chatbot.entity.Formality;
import com.replime.chatbot.entity.Tone;
import com.replime.chatbot.entity.Verbosity;
@Getter
@Setter
public class ChatbotConfigUpdateDTO {

    private String name;

    private String description;

    private String greetingMessage;

    private Boolean talkLikeMe;

    private Tone tone;

    private Verbosity verbosity;

    private Formality formality;
}
