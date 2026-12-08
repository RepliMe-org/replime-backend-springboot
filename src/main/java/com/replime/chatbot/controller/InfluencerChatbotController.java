package com.replime.chatbot.controller;

import com.replime.chatbot.dto.ChatbotConfigRequestDTO;
import com.replime.chatbot.dto.ChatbotConfigResponseDTO;
import com.replime.chatbot.dto.ChatbotConfigUpdateDTO;
import com.replime.chatbot.dto.InfluencerChatbotResponseDTO;
import com.replime.chatbot.dto.InfluencerMessageClassesDTO;
import com.replime.chatbot.dto.MessageClassResponseDTO;
import com.replime.chatbot.entity.ChatbotStatus;
import com.replime.chatbot.service.ChatbotConfigService;
import com.replime.chatbot.service.ChatbotService;
import com.replime.shared.dto.ApiResponseDTO;
import com.replime.training.dto.TrainingSourceRequestDTO;
import com.replime.training.dto.VideoResponseDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/influencer/chatbot")
@PreAuthorize("hasRole('INFLUENCER')")
@Tag(
    name = "Influencer Chatbot",
    description = "Endpoints for influencer chatbot management"
)
public class InfluencerChatbotController {

    @Autowired
    private ChatbotService chatbotService;

    @Autowired
    private ChatbotConfigService chatbotConfigService;

    @GetMapping
    @Operation(
        description = "Retrieve the influencer's chatbot configuration and details"
    )
    public ResponseEntity<InfluencerChatbotResponseDTO> getInfluencerChatbot(
        @RequestHeader("Authorization") String token
    ) {
        return chatbotService.getInfluencerChatbot(token);
    }

    @GetMapping("/status")
    @Operation(
        description = "Get the current status of the influencer's chatbot"
    )
    public ResponseEntity<ChatbotStatus> getChatbotStatus(
        @RequestHeader("Authorization") String token
    ) {
        return chatbotService.getChatbotStatus(token);
    }

    @PostMapping("/config")
    @Operation(description = "Create and save initial chatbot configuration")
    public ResponseEntity<String> saveChatbotConfig(
        @Valid @RequestBody ChatbotConfigRequestDTO requestDTO,
        @RequestHeader("Authorization") String token
    ) {
        return chatbotConfigService.saveChatbotConfig(requestDTO, token);
    }

    @PutMapping("/config")
    @Operation(description = "Update existing chatbot configuration")
    public ResponseEntity<ChatbotConfigResponseDTO> updateChatbotConfig(
        @RequestBody ChatbotConfigUpdateDTO requestDTO,
        @RequestHeader("Authorization") String token
    ) {
        return chatbotConfigService.updateChatbotConfig(requestDTO, token);
    }

    @PatchMapping("/category/{categoryId}")
    @Operation(description = "Assign a category to the influencer's chatbot")
    public ResponseEntity<ApiResponseDTO> assignCategory(
        @PathVariable Long categoryId,
        @RequestHeader("Authorization") String token
    ) {
        chatbotService.assignCategory(categoryId, token);
        return ResponseEntity.ok(
                ApiResponseDTO.builder()
                        .success(true)
                        .message("category assigned successfully")
                        .build()
        );
    }

    @GetMapping("/message-classes")
    @Operation(
        description = "Get all message classes available for the influencer's chatbot category"
    )
    public ResponseEntity<InfluencerMessageClassesDTO> getAllMessageClasses(
        @RequestHeader("Authorization") String token
    ) {
        return ResponseEntity.ok(
            chatbotService.getInfluencerClassificationContext(token)
        );
    }

    @PutMapping("/message-classes")
    @Operation(
        description = "Select and assign message classes from available system classes to the chatbot"
    )
    public ResponseEntity<List<MessageClassResponseDTO>> chooseMessageClasses(
        @RequestBody List<Long> messageClassIds,
        @RequestHeader("Authorization") String token
    ) {
        return ResponseEntity.ok(
                chatbotService.chooseMessageClassesForChatbot(messageClassIds, token)
        );
    }

    @PostMapping("/message-classes")
    @Operation(
        description = "Create custom message classes for the influencer's chatbot"
    )
    public ResponseEntity<ApiResponseDTO> createCustomMessageClasses(
        @RequestBody List<String> messageClassesNames,
        @RequestHeader("Authorization") String token
    ) {
        chatbotService.createMessageClassesForSpecificChatbot(
            token,
            messageClassesNames
        );
        return ResponseEntity.ok(
            ApiResponseDTO.builder()
                    .success(true)
                    .message("Custom message classes created and assigned to chatbot successfully")
                    .build()
        );
    }

    @DeleteMapping("/message-classes/{messageClassId}")
    @Operation(
        description = "Delete a message class from the chatbot. " +
            "If CUSTOM class, delete it permanently. If SYSTEM class, only remove it from this chatbot."
    )
    public ResponseEntity<ApiResponseDTO> removeMessageClass(
        @PathVariable Long messageClassId,
        @RequestHeader("Authorization") String token
    ) {
        chatbotService.removeMessageClassFromChatbot(messageClassId, token);
        return ResponseEntity.ok(
                ApiResponseDTO.builder()
                        .success(true)
                        .message("Message class removed from chatbot successfully")
                        .build()
        );
    }

    // ---- Training Sources APIs ----

    @PostMapping("/training-sources")
    @Operation(description = "Add a new training source to the chatbot")
    public ResponseEntity<List<VideoResponseDTO>> addTrainingSource(
        @Valid @RequestBody TrainingSourceRequestDTO sourceRequest,
        @RequestHeader("Authorization") String token
    ) {

        return ResponseEntity.accepted().body(chatbotService.addTrainingSourceToChatbot(sourceRequest, token));
    }

    @DeleteMapping("/videos/{youtubeVideoId}")
    @Operation(description = "Remove a video from the chatbot's training sources")
    public ResponseEntity<String> removeVideo(
            @PathVariable String youtubeVideoId,
            @RequestHeader("Authorization") String token
    ){
        chatbotService.deleteVideoFromChatbot(youtubeVideoId, token);
        return ResponseEntity.ok("Video removed successfully");
    }

    @PostMapping("/videos/{videoId}/retry")
    @Operation(description = "Retry a failed or dead video ingestion")
    public ResponseEntity<VideoResponseDTO> retryVideo(
            @PathVariable Long videoId,
            @RequestHeader("Authorization") String token
    ) {
        return ResponseEntity.ok(chatbotService.retryVideo(videoId, token));
    }

    @GetMapping("/videos")
    @Operation(description = "Get all videos associated with the chatbot's training sources")
    public ResponseEntity<List<VideoResponseDTO>> getAllVideos(
            @RequestHeader("Authorization") String token)
    {
        return ResponseEntity.ok(chatbotService.getAllVideosOfChatbot(token));
    }

}
