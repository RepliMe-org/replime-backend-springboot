package com.replime.ai.controller;

import com.replime.ai.dto.UpdateAiDescriptionRequestDTO;
import com.replime.ai.dto.UpdateVideoStatusRequestDTO;
import com.replime.chat.dto.MessageDto;
import com.replime.chat.service.MessageService;
import com.replime.chatbot.service.ChatbotConfigService;
import com.replime.training.service.VideoService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/internal")
@Slf4j
public class InternalController {
    @Autowired
    private VideoService videoService;

    @Autowired
    private SimpMessagingTemplate messagingTemplate;
    @Autowired
    private MessageService messageService;
    @Autowired
    private ChatbotConfigService chatbotConfigService;

    @PatchMapping("/update-video-status/{videoId}")
    public ResponseEntity<String> updateVideoStatus(
            @PathVariable String videoId, @RequestBody UpdateVideoStatusRequestDTO request) {
        log.info(
                "Internal video status callback received youtubeVideoId={} status={} failedStage={}",
                videoId,
                request.getStatus(),
                request.getFailedStage()
        );
        videoService.updateVideoStatus(videoId,request);
        return ResponseEntity.ok("Video status updated successfully");
    }

    @PatchMapping("/chatbots/{chatbotId}/ai-description")
    public ResponseEntity<String> updateAiDescription(
            @PathVariable UUID chatbotId,
            @RequestBody UpdateAiDescriptionRequestDTO request) {
        chatbotConfigService.updateAiGeneratedDescription(chatbotId, request.getDescription());
        return ResponseEntity.ok("AI description updated successfully");
    }

    @GetMapping("/ws-test")
    public void testWs() {
        messagingTemplate.convertAndSend("/topic/test", "HELLO");
    }

    @PutMapping("/messages/{messageId}")
    public ResponseEntity<MessageDto> updateMessageClasses(
            @PathVariable Long messageId,
            @RequestBody Long messageClassId
    ){

        return ResponseEntity.ok(messageService.classifyMessage(messageId,messageClassId));
    }
}
