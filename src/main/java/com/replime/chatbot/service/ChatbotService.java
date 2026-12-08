package com.replime.chatbot.service;

import com.replime.analytics.entity.AnalyticsReport;
import com.replime.analytics.repo.AnalyticsReportRepo;
import com.replime.chat.entity.ChatSession;
import com.replime.chat.repo.ChatSessionRepo;
import com.replime.chatbot.dto.AdminChatbotResponseDTO;
import com.replime.chatbot.dto.InfluencerChatbotResponseDTO;
import com.replime.chatbot.dto.InfluencerMessageClassesDTO;
import com.replime.chatbot.dto.MessageClassResponseDTO;
import com.replime.chatbot.dto.PublicChatbotResponseDTO;
import com.replime.chatbot.entity.Chatbot;
import com.replime.chatbot.entity.ChatbotCategory;
import com.replime.chatbot.entity.ChatbotConfig;
import com.replime.chatbot.entity.ChatbotStatus;
import com.replime.chatbot.entity.MessageClass;
import com.replime.chatbot.entity.MessageClassType;
import com.replime.chatbot.repo.ChatbotCategoryRepo;
import com.replime.chatbot.repo.ChatbotRepo;
import com.replime.chatbot.repo.MessageClassRepo;
import com.replime.influencer.entity.InfluencerVerification;
import com.replime.influencer.entity.VerificationStatus;
import com.replime.influencer.repo.InfluencerVerificationRepo;
import com.replime.influencer.service.YoutubeClientService;
import com.replime.shared.exception.InvalidClassificationException;
import com.replime.shared.exception.InvalidSourceException;
import com.replime.shared.exception.ResourceConflictException;
import com.replime.shared.exception.ResourceNotFoundException;
import com.replime.shared.exception.TrainingSourceException;
import com.replime.training.dto.TrainingSourceRequestDTO;
import com.replime.training.dto.VideoResponseDTO;
import com.replime.training.entity.SourceType;
import com.replime.training.service.TrainingSourceService;
import com.replime.training.service.VideoService;
import com.replime.user.entity.Role;
import com.replime.user.entity.User;
import com.replime.user.repo.UserRepo;
import com.replime.user.security.JwtService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class ChatbotService {

    @Autowired
    private ChatbotRepo chatbotRepo;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private ChatbotCategoryRepo chatbotCategoryRepo;

    @Autowired
    private InfluencerVerificationRepo influencerVerificationRepo;

    @Autowired
    private AnalyticsReportRepo analyticsReportRepo;

    @Autowired
    private ChatSessionRepo chatSessionRepo;

    @Autowired
    private MessageClassRepo messageClassRepo;

    @Autowired
    private UserRepo userRepo;

    @Autowired
    private MessageClassService messageClassService;
    @Autowired
    private TrainingSourceService trainingSourceService;
    @Autowired
    private YoutubeClientService youtubeClientService;
    @Autowired
    private VideoService videoService;

    public void createChatbot(User user) {
        Chatbot chatbot = Chatbot.builder()
            .influencer(user)
            .status(ChatbotStatus.CONFIGURING)
            .createdAt(LocalDateTime.now())
            .build();
        Chatbot savedChatbot = chatbotRepo.save(chatbot);
        Chatbot createdChatbot = savedChatbot != null ? savedChatbot : chatbot;
        log.info(
            "Created chatbot chatbotId={} influencerId={} email={} status={}",
            createdChatbot.getId(),
            user.getId(),
            user.getEmail(),
            createdChatbot.getStatus()
        );
    }

    public ResponseEntity<List<PublicChatbotResponseDTO>> getPublicChatbots() {
        List<Chatbot> chatbots = chatbotRepo.findAllByIsPublicTrueWithDetails();

        // Batch-fetch verifications for all influencers in one query instead of
        // one influencerVerificationRepo.findByUser(...) call per chatbot (N+1 fix).
        List<User> influencers = chatbots
            .stream()
            .map(Chatbot::getInfluencer)
            .filter(java.util.Objects::nonNull)
            .distinct()
            .collect(Collectors.toList());
        java.util.Map<Long, InfluencerVerification> verificationsByInfluencerId = influencerVerificationRepo
            .findAllByUserIn(influencers)
            .stream()
            .collect(Collectors.toMap(
                v -> v.getUser().getId(),
                v -> v,
                (existing, duplicate) -> existing
            ));

        List<PublicChatbotResponseDTO> browseDTOs = chatbots
            .stream()
            .map(chatbot -> mapToPublicChatbotResponseDTO(
                chatbot,
                chatbot.getInfluencer() != null
                    ? verificationsByInfluencerId.get(chatbot.getInfluencer().getId())
                    : null
            ))
            .collect(Collectors.toList());
        return ResponseEntity.ok(browseDTOs);
    }

    public ResponseEntity<List<InfluencerChatbotResponseDTO>> getAllChatbots() {
        List<Chatbot> chatbots = chatbotRepo.findAll();
        List<InfluencerChatbotResponseDTO> responseDTOs = chatbots
            .stream()
            .map(this::mapToInfluencerChatbotResponseDTO)
            .collect(Collectors.toList());
        return ResponseEntity.ok(responseDTOs);
    }

    private PublicChatbotResponseDTO mapToPublicChatbotResponseDTO(
        Chatbot chatbot
    ) {
        InfluencerVerification influencerVerification = influencerVerificationRepo.findByUser(chatbot.getInfluencer());
        return mapToPublicChatbotResponseDTO(chatbot, influencerVerification);
    }

    private PublicChatbotResponseDTO mapToPublicChatbotResponseDTO(
        Chatbot chatbot,
        InfluencerVerification influencerVerification
    ) {
        return PublicChatbotResponseDTO.builder()
            .id(chatbot.getId())
            .influencerUsername(chatbot.getInfluencer().getUsername())
            .chatbotName(
                chatbot.getConfig() != null ? chatbot.getConfig().getName() : ""
            )
            .chatbotDescription(
                chatbot.getConfig() != null
                    ? chatbot.getConfig().getDescription()
                    : ""
            )
            .greetingMessage(
                chatbot.getConfig() != null
                    ? chatbot.getConfig().getGreetingMessage()
                    : ""
            )
            .avatarUrl(influencerVerification != null ? influencerVerification.getAvatarUrl() : null)
                .channelHandle(influencerVerification != null ? influencerVerification.getHandle() : null)
                .categoryName(chatbot.getCategory() != null ? chatbot.getCategory().getName() : null)
            .status(chatbot.getStatus())
            .build();
    }

    private InfluencerChatbotResponseDTO mapToInfluencerChatbotResponseDTO(
        Chatbot chatbot
    ) {
        ChatbotConfig config = chatbot.getConfig();
        InfluencerVerification influencerVerification = influencerVerificationRepo.findByUser(chatbot.getInfluencer());
        return InfluencerChatbotResponseDTO.builder()
            .chatbotInfo(InfluencerChatbotResponseDTO.ChatbotInfo.builder()
                .id(chatbot.getId())
                .influencerUsername(chatbot.getInfluencer().getUsername())
                .status(chatbot.getStatus())
                .isPublic(chatbot.isPublic())
                .createdAt(chatbot.getCreatedAt())
                .build())
            .configInfo(InfluencerChatbotResponseDTO.ConfigInfo.builder()
                .configId(config != null ? config.getId() : null)
                .chatbotName(config != null ? config.getName() : "")
                .chatbotDescription(config != null ? config.getDescription() : "")
                .greetingMessage(config != null ? config.getGreetingMessage() : "")
                .avatarUrl(influencerVerification != null ? influencerVerification.getAvatarUrl() : null)
                .talkLikeMe(config != null && config.isTalkLikeMe())
                .tone(config != null ? config.getTone() : null)
                .verbosity(config != null ? config.getVerbosity() : null)
                .formality(config != null ? config.getFormality() : null)
                .configCreatedAt(config != null ? config.getCreatedAt() : null)
                .build())
            .build();
    }

    private AdminChatbotResponseDTO mapToAdminChatbotResponseDTO(
        Chatbot chatbot
    ) {
        ChatbotConfig config = chatbot.getConfig();
        InfluencerVerification influencerVerification = influencerVerificationRepo.findByUser(chatbot.getInfluencer());
        return AdminChatbotResponseDTO.builder()
            .id(chatbot.getId())
            .chatbotName(config != null ? config.getName() : "")
            .chatbotCategory(chatbot.getCategory() != null ? chatbot.getCategory().getName() : "")
            .avatarUrl(influencerVerification != null ? influencerVerification.getAvatarUrl() : null)
            .numberOfIngestedVideos(trainingSourceService.getTotalNumberOfVideosOfChatbot(chatbot.getId()))
            .channelHandle(influencerVerification != null ? influencerVerification.getHandle() : null)
            .influencerUsername(chatbot.getInfluencer().getUsername())
            .chatbotDescription(config != null ? config.getDescription() : "")
            .greetingMessage(config != null ? config.getGreetingMessage() : "")
            .status(chatbot.getStatus())
            .publicChatbot(chatbot.isPublic())
            .build();
    }

    public ResponseEntity<PublicChatbotResponseDTO> getChatbotById(UUID id) {
        if (id == null) {
            return ResponseEntity.badRequest().build();
        }
        return chatbotRepo
            .findById(id)
            .map(this::mapToPublicChatbotResponseDTO)
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }

    public ResponseEntity<InfluencerChatbotResponseDTO> getInfluencerChatbot(
        String token
    ) {
        User user = jwtService.extractUser(token);
        Chatbot chatbot = chatbotRepo.findByInfluencerId(user.getId());
        if (chatbot == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(mapToInfluencerChatbotResponseDTO(chatbot));
    }

    public ResponseEntity<
        List<AdminChatbotResponseDTO>
    > getAllChatbotsForAdmin() {
        List<Chatbot> chatbots = chatbotRepo.findAll();
        List<AdminChatbotResponseDTO> responseDTOs = chatbots
            .stream()
            .map(this::mapToAdminChatbotResponseDTO)
            .collect(Collectors.toList());
        return ResponseEntity.ok(responseDTOs);
    }

    public ResponseEntity<String> updateChatbotStatus(UUID id, String status) {
        Chatbot chatbot = chatbotRepo.findById(id).orElse(null);
        if (chatbot == null) {
            return ResponseEntity.notFound().build();
        }
        try {
            ChatbotStatus newStatus = ChatbotStatus.valueOf(
                status.toUpperCase()
            );
            chatbot.setStatus(newStatus);
            chatbotRepo.save(chatbot);
            return ResponseEntity.ok("Chatbot status updated successfully");
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body("Invalid status value");
        }
    }

    public ResponseEntity<String> updateChatbotVisibility(
        UUID id,
        boolean isPublic
    ) {
        Chatbot chatbot = chatbotRepo.findById(id).orElse(null);
        if (chatbot == null) {
            return ResponseEntity.notFound().build();
        }
        chatbot.setPublic(isPublic);
        chatbotRepo.save(chatbot);
        return ResponseEntity.ok("Chatbot visibility updated successfully");
    }

    @Transactional
    public ResponseEntity<String> deleteChatbotForAdmin(UUID id) {
        if (id == null) {
            return ResponseEntity.badRequest().body("Chatbot id is required");
        }

        Chatbot chatbot = chatbotRepo.findById(id).orElse(null);
        if (chatbot == null) {
            return ResponseEntity.notFound().build();
        }

        User influencer = chatbot.getInfluencer();
        log.info(
            "Admin chatbot deletion started chatbotId={} influencerId={} trainingSourceCount={}",
            chatbot.getId(),
            influencer != null ? influencer.getId() : null,
            chatbot.getTrainingSources() != null ? chatbot.getTrainingSources().size() : 0
        );

        videoService.deleteIndexedChunksForChatbot(chatbot);

        List<AnalyticsReport> analyticsReports = analyticsReportRepo.findByChatbotId(id);
        analyticsReportRepo.deleteAll(analyticsReports);
        analyticsReportRepo.flush();

        List<ChatSession> chatSessions = chatSessionRepo.findByChatbotId(id);
        chatSessionRepo.deleteAll(chatSessions);
        chatSessionRepo.flush();

        List<MessageClass> assignedMessageClasses =
            messageClassRepo.findByChatbotsContaining(chatbot);
        chatbot.getMessageClasses().clear();
        assignedMessageClasses.forEach(messageClass ->
            messageClass.getChatbots().remove(chatbot)
        );
        messageClassRepo.saveAll(assignedMessageClasses);
        chatbotRepo.saveAndFlush(chatbot);

        List<MessageClass> customMessageClassesToDelete = assignedMessageClasses
            .stream()
            .filter(messageClass -> messageClass.getType() == MessageClassType.CUSTOM)
            .filter(messageClass -> messageClass.getChatbots().isEmpty())
            .toList();
        messageClassRepo.deleteAll(customMessageClassesToDelete);
        messageClassRepo.flush();

        if (influencer != null) {
            List<InfluencerVerification> influencerVerifications = influencerVerificationRepo.findAllByUser(influencer);
            influencerVerificationRepo.deleteAll(influencerVerifications);
            influencer.setRole(Role.USER);
            userRepo.save(influencer);
            log.info(
                "Influencer demoted after chatbot deletion chatbotId={} influencerId={} deletedVerificationCount={}",
                chatbot.getId(),
                influencer.getId(),
                influencerVerifications.size()
            );
        }

        chatbotRepo.delete(chatbot);
        log.info(
            "Admin chatbot deletion completed chatbotId={} deletedAnalyticsReports={} deletedChatSessions={} detachedMessageClasses={} deletedCustomMessageClasses={}",
            chatbot.getId(),
            analyticsReports.size(),
            chatSessions.size(),
            assignedMessageClasses.size(),
            customMessageClassesToDelete.size()
        );
        return ResponseEntity.ok(
            "Chatbot and related data deleted successfully; influencer demoted to user"
        );
    }

    public ResponseEntity<ChatbotStatus> getChatbotStatus(String token) {
        User user = jwtService.extractUser(token);
        Chatbot chatbot = chatbotRepo.findByInfluencerId(user.getId());
        if (chatbot == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(chatbot.getStatus());
    }

    public void assignCategory(Long categoryId, String token) {
        User user = jwtService.extractUser(token);
        Chatbot chatbot = chatbotRepo.findByInfluencerId(user.getId());

        ChatbotCategory category = chatbotCategoryRepo
            .findById(categoryId)
            .orElseThrow(() ->
                new RuntimeException("Chatbot category not found")
            );

        chatbot.setCategory(category);
        chatbotRepo.save(chatbot);
    }

    public Chatbot getChatbotByUser(User user) {
        //return chatbot by user id or else throw resource not found exception
        Chatbot chatbot = chatbotRepo.findByInfluencerId(user.getId());
        if (chatbot == null) {
            throw new ResourceNotFoundException(
                "Chatbot not found for influencer"
            );
        }
        return chatbot;
    }

    public List<MessageClassResponseDTO> getAllMessageClassesAssignedToChatbot(
        String token
    ) {
        User user = jwtService.extractUser(token.substring(7));
        Chatbot chatbot = getChatbotByUser(user);

        if (chatbot.getCategory() == null) {
            throw new ResourceNotFoundException(
                "Chatbot category not yet set for influencer"
            );
        }
        return messageClassService.getAllMessageClassesByUserChatbot(chatbot);
    }

    public InfluencerMessageClassesDTO getInfluencerClassificationContext(String token) {
        User user = jwtService.extractUser(token.substring(7));
        Chatbot chatbot = getChatbotByUser(user);

        if (chatbot.getCategory() == null) {
            throw new ResourceNotFoundException(
                "Chatbot category not yet set for influencer"
            );
        }

        return messageClassService.getInfluencerClassificationContext(chatbot);
    }

    public List<MessageClassResponseDTO> chooseMessageClassesForChatbot(
        List<Long> messageClassIds,
        String token
    ) {
        User user = jwtService.extractUser(token.substring(7));
        Chatbot chatbot = getChatbotByUser(user);
        for (Long messageClassId : messageClassIds) {
            if (chatbot.getMessageClasses().stream().anyMatch(mc -> mc.getId().equals(messageClassId))) {
                throw new ResourceConflictException("Message class with id " + messageClassId + " is already assigned to the chatbot");
            }

            if (!messageClassService.isMessageClassIdValidForChatbot(messageClassId, chatbot)) {
                throw new InvalidClassificationException("Message class with id " + messageClassId + " is not valid for the chatbot's category");
            }
        }
        return messageClassService.assignClassesToChatbot(messageClassIds, chatbot);
    }

    public void createMessageClassesForSpecificChatbot(
            String token, List<String> messageClassesNames
    ) {
        User user = jwtService.extractUser(token.substring(7));
        Chatbot chatbot = getChatbotByUser(user);
        messageClassService.createCustomMessageClassesForChatbot(chatbot, messageClassesNames);
    }

    public void removeMessageClassFromChatbot(Long messageClassId, String token) {
        User user = jwtService.extractUser(token.substring(7));
        Chatbot chatbot = getChatbotByUser(user);
        messageClassService.removeMessageClassFromChatbot(messageClassId,chatbot);
    }

    @Transactional
    public List<VideoResponseDTO> addTrainingSourceToChatbot(TrainingSourceRequestDTO sourceRequest, String token) {
        User user = jwtService.extractUser(token.substring(7));
        Chatbot chatbot = getChatbotByUser(user);
        log.info(
            "Chatbot training source request received chatbotId={} influencerId={} email={} sourceType={} sourceValue={} lastN={}",
            chatbot.getId(),
            user.getId(),
            user.getEmail(),
            sourceRequest.getSourceType(),
            sourceRequest.getSourceValue(),
            sourceRequest.getLast_n()
        );
        if (sourceRequest.getSourceType() == SourceType.LAST_N){
            List<VideoResponseDTO> response = trainingSourceService.addTrainingSourceToChatbot(sourceRequest, chatbot);
            log.info(
                "Last-N training source accepted chatbotId={} influencerId={} queuedVideoCount={}",
                chatbot.getId(),
                user.getId(),
                response.size()
            );
            return response;
        }

        if (isThisSourceBelongsToVerifiedChannel(user, sourceRequest)) {
            List<VideoResponseDTO> response = trainingSourceService.addTrainingSourceToChatbot(sourceRequest, chatbot);
            log.info(
                "Training source ownership verified chatbotId={} influencerId={} queuedVideoCount={}",
                chatbot.getId(),
                user.getId(),
                response.size()
            );
            return response;
        } else {
            log.warn(
                "Training source rejected because it does not belong to verified channel chatbotId={} influencerId={} sourceType={} sourceValue={}",
                chatbot.getId(),
                user.getId(),
                sourceRequest.getSourceType(),
                sourceRequest.getSourceValue()
            );
            throw new TrainingSourceException(
                "NOT_YOUR_VIDEO",
                "This video does not belong to your channel",
                HttpStatus.FORBIDDEN
            );
        }
    }

    private boolean isThisSourceBelongsToVerifiedChannel(
            User user, TrainingSourceRequestDTO sourceRequest) {
        if (sourceRequest.getSourceType() == SourceType.LAST_N) {
            return true;
        }

        String url = sourceRequest.getSourceValue();
        if (url == null) return false;

        return influencerVerificationRepo
                .findByUserAndStatusIn(user, List.of(VerificationStatus.VERIFIED))
                .map(verification -> {
                    // check if the url starts with or contains the channelUrl or uses channelId if applicable
                    // simplified check: just check if the url contains the channelUrl or vice versa
                    if (verification.getChannelUrl() != null && url.contains(verification.getChannelUrl())) {
                        return true;
                    }
                    if (verification.getChannelId() != null && url.contains(verification.getChannelId())) {
                        return true;
                    }

                    if (verification.getChannelId() != null) {
                        try {
                            if (sourceRequest.getSourceType() == SourceType.VIDEO) {
                                return youtubeClientService.isVideoUrlFromChannel(url, verification.getChannelId());
                            } else if (sourceRequest.getSourceType() == SourceType.PLAYLIST) {
                                return youtubeClientService.isPlaylistUrlFromChannel(url, verification.getChannelId());
                            }
                        } catch (Exception e) {
                            throw new InvalidSourceException("Failed to verify source URL against YouTube API.", e);
                        }
                    }

                    return false;
                })
                .orElse(false);
    }

    @Transactional
    public void deleteVideoFromChatbot(String youtubeVideoId, String token) {
        User user = jwtService.extractUser(token.substring(7));
        Chatbot chatbot = getChatbotByUser(user);

        videoService.deleteVideoFromChatbot(youtubeVideoId, chatbot);
    }

    @Transactional
    public VideoResponseDTO retryVideo(Long videoId, String token) {
        User user = jwtService.extractUser(token.substring(7));
        Chatbot chatbot = getChatbotByUser(user);
        return videoService.retryVideo(videoId, chatbot);
    }

    public void fetchChannelVideosToChatbot(Chatbot chatbot, User influencer) {
        String channelId = influencerVerificationRepo.findByUser(influencer).getChannelId();
        trainingSourceService.addInitialTrainingSource(chatbot,channelId);
    }

    public List<VideoResponseDTO> getAllVideosOfChatbot(String token) {
        User user = jwtService.extractUser(token.substring(7));
        Chatbot chatbot = getChatbotByUser(user);
        return videoService.getAllVideosOfChatbot(chatbot);
    }
}
