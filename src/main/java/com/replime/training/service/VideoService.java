package com.replime.training.service;

import com.replime.ai.dto.DeleteVideoRequestDTO;
import com.replime.ai.dto.UpdateVideoStatusRequestDTO;
import com.replime.ai.dto.VideoIndexRequestDTO;
import com.replime.ai.service.FastApiService;
import com.replime.chatbot.entity.Chatbot;
import com.replime.chatbot.entity.ChatbotStatus;
import com.replime.chatbot.repo.ChatbotRepo;
import com.replime.influencer.entity.VerificationStatus;
import com.replime.influencer.repo.InfluencerVerificationRepo;
import com.replime.influencer.service.YoutubeClientService;
import com.replime.shared.exception.ResourceNotFoundException;
import com.replime.shared.exception.TrainingSourceException;
import com.replime.training.dto.SyncStatusMessageDTO;
import com.replime.training.dto.TrainingSourceRequestDTO;
import com.replime.training.dto.VideoResponseDTO;
import com.replime.training.entity.FailedStage;
import com.replime.training.entity.SourceType;
import com.replime.training.entity.SyncStatus;
import com.replime.training.entity.TrainingSource;
import com.replime.training.entity.Video;
import com.replime.training.messaging.VideoIndexPublisher;
import com.replime.training.repo.TrainingSourceRepository;
import com.replime.training.repo.VideoRepository;
import com.replime.user.entity.User;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class VideoService {

    private static final boolean USE_DIRECT_INDEXING = false;

    @Autowired
    private VideoRepository videoRepository;
    @Autowired
    private FastApiService fastApiService;
    @Autowired
    private YoutubeClientService youtubeClientService;
    @Autowired
    private InfluencerVerificationRepo influencerVerificationRepo;
    @Autowired
    private TrainingSourceRepository trainingSourceRepository;
    @Autowired
    private ChatbotRepo chatbotRepo;

    @Autowired
    private SimpMessagingTemplate messagingTemplate;

    @Autowired
    private VideoIndexPublisher videoIndexPublisher;

    public List<Video> fetchAndSaveVideosForTrainingSource(
            TrainingSourceRequestDTO sourceRequest,
            TrainingSource trainingSource,
            Chatbot chatbot
    ) {
        long startedAt = System.nanoTime();
        List<Video> videosToSave;

        if (sourceRequest.getSourceType() == SourceType.PLAYLIST) {
            String playlistId = youtubeClientService.extractPlaylistId(sourceRequest.getSourceValue());
            if (playlistId != null) {
                videosToSave = youtubeClientService.getVideosFromPlaylist(playlistId);
            } else {
                throw new TrainingSourceException("INVALID_URL", "Could not extract playlist ID from URL", HttpStatus.BAD_REQUEST);
            }
        } else {
            videosToSave = new ArrayList<>();
            if (sourceRequest.getSourceType() == SourceType.VIDEO) {
                String videoId = youtubeClientService.extractVideoId(sourceRequest.getSourceValue());
                if (videoId == null) {
                    throw new TrainingSourceException("INVALID_URL", "Could not extract video ID from URL", HttpStatus.BAD_REQUEST);
                }
                if (videoRepository.existsByYoutubeVideoIdAndSyncStatusNot(videoId, SyncStatus.DELETED)) {
                    throw new TrainingSourceException("ALREADY_INGESTED", "This video is already in your knowledge base", HttpStatus.CONFLICT);
                }
                Video video = youtubeClientService.getVideoDetailsForEntity(videoId);
                if (video == null) {
                    throw new TrainingSourceException("VIDEO_NOT_FOUND", "YouTube video does not exist", HttpStatus.BAD_REQUEST);
                }
                videosToSave.add(video);
            } else if (sourceRequest.getSourceType() == SourceType.LAST_N) {
                User user = chatbot.getInfluencer();
                influencerVerificationRepo.findByUserAndStatusIn(user, List.of(VerificationStatus.VERIFIED))
                        .ifPresent(verification -> {
                            String channelId = verification.getChannelId();
                            if (channelId != null && sourceRequest.getLast_n() != null) {
                                List<Video> latestVideos = youtubeClientService.getLatestVideosFromChannel(channelId, sourceRequest.getLast_n());
                                videosToSave.addAll(latestVideos);
                            }
                        });
            }
        }

        List<Video> successfullySavedVideos = new ArrayList<>();
        for (Video video : videosToSave) {
            if (video.getYoutubeVideoId() != null &&
                    !videoRepository.existsByYoutubeVideoIdAndSyncStatusNot(video.getYoutubeVideoId(), SyncStatus.DELETED)) {
                video.setTrainingSource(trainingSource);
                video = videoRepository.save(video);
                successfullySavedVideos.add(video);
            }
        }

        log.info(
                "Prepared videos for training source chatbotId={} trainingSourceId={} sourceType={} fetchedVideoCount={} savedVideoCount={} durationMs={}",
                chatbot.getId(),
                trainingSource.getId(),
                sourceRequest.getSourceType(),
                videosToSave.size(),
                successfullySavedVideos.size(),
                elapsedMs(startedAt)
        );
        return successfullySavedVideos;
    }

    public void indexSavedVideos(List<Video> successfullySavedVideos, Chatbot chatbot) {
        if (successfullySavedVideos.isEmpty()) {
            return;
        }

        log.info(
                "Dispatching video indexing chatbotId={} videoCount={} mode={}",
                chatbot.getId(),
                successfullySavedVideos.size(),
                USE_DIRECT_INDEXING ? "direct-fastapi" : "rabbitmq"
        );

        if (USE_DIRECT_INDEXING) {
            List<VideoIndexRequestDTO.VideoItem> videoItems = successfullySavedVideos.stream()
                    .map(video -> VideoIndexRequestDTO.VideoItem.builder()
                            .youtubeVideoId(video.getYoutubeVideoId())
                            .videoTitle(video.getTitle())
                            .build())
                    .toList();

            VideoIndexRequestDTO videoIndexRequestDTO = VideoIndexRequestDTO.builder()
                    .chatbotId(chatbot.getId().toString())
                    .videos(videoItems)
                    .build();

            fastApiService.indexVideos(videoIndexRequestDTO);
        } else {
            videoIndexPublisher.publishForIndexing(successfullySavedVideos);
        }
    }

    @Transactional
    public void deleteVideoFromChatbot(String youtubeVideoId, Chatbot chatbot) {
        long startedAt = System.nanoTime();
        Video video = videoRepository.findByYoutubeVideoIdAndSyncStatusNot(youtubeVideoId, SyncStatus.DELETED)
                .orElseThrow(() -> new ResourceNotFoundException("Video not found with id: " + youtubeVideoId));

        Chatbot videoChatbot = video.getTrainingSource().getChatbot();
        if (!videoChatbot.getId().equals(chatbot.getId())) {
            throw new TrainingSourceException(
                    "FORBIDDEN",
                    "This video does not belong to your chatbot",
                    HttpStatus.FORBIDDEN
            );
        }

        DeleteVideoRequestDTO deleteVideoRequestDTO = buildDeleteVideoRequest(video);

        try {
            Map<String, Object> response = fastApiService.deleteVideoChunks(deleteVideoRequestDTO);
            log.info(
                    "Deleted indexed chunks for single video chatbotId={} youtubeVideoId={} deletedChunks={}",
                    chatbot.getId(),
                    youtubeVideoId,
                    response.get("deleted_chunks")
            );
        } catch (Exception e) {
            throw new TrainingSourceException(
                    "AI_SERVICE_ERROR",
                    "Failed to delete video chunks from AI service: " + e.getMessage(),
                    HttpStatus.INTERNAL_SERVER_ERROR
            );
        }

        video.setSyncStatus(SyncStatus.DELETED);
        videoRepository.save(video);
        log.info(
                "Video deleted from chatbot chatbotId={} youtubeVideoId={} durationMs={}",
                chatbot.getId(),
                youtubeVideoId,
                elapsedMs(startedAt)
        );
    }

    public void deleteIndexedChunksForChatbot(Chatbot chatbot) {
        long startedAt = System.nanoTime();
        List<Video> videos = new ArrayList<>();
        for (TrainingSource trainingSource : chatbot.getTrainingSources()) {
            videos.addAll(videoRepository.findByTrainingSourceAndSyncStatusNot(trainingSource, SyncStatus.DELETED));
        }

        int deletedRequestCount = 0;
        for (Video video : videos) {
            if (video.getYoutubeVideoId() == null) {
                continue;
            }

            DeleteVideoRequestDTO deleteVideoRequestDTO = buildDeleteVideoRequest(video);

            try {
                Map<String, Object> response = fastApiService.deleteVideoChunks(deleteVideoRequestDTO);
                deletedRequestCount++;
                log.info(
                        "Deleted indexed chunks during chatbot cleanup chatbotId={} youtubeVideoId={} deletedChunks={}",
                        chatbot.getId(),
                        video.getYoutubeVideoId(),
                        response.get("deleted_chunks")
                );
            } catch (Exception e) {
                throw new TrainingSourceException(
                        "AI_SERVICE_ERROR",
                        "Failed to delete video chunks from AI service: " + e.getMessage(),
                        HttpStatus.INTERNAL_SERVER_ERROR
                );
            }
        }

        log.info(
                "Finished indexed chunk cleanup for chatbot chatbotId={} candidateVideoCount={} deleteRequestCount={} durationMs={}",
                chatbot.getId(),
                videos.size(),
                deletedRequestCount,
                elapsedMs(startedAt)
        );
    }

    private DeleteVideoRequestDTO buildDeleteVideoRequest(Video video) {
        return DeleteVideoRequestDTO.builder()
                .youtubeVideoId(video.getYoutubeVideoId())
                .chatbotId(video.getTrainingSource().getChatbot().getId().toString())
                .build();
    }

    @Transactional
    public VideoResponseDTO retryVideo(Long videoId, Chatbot chatbot) {
        Video video = videoRepository.findByIdAndSyncStatusNot(videoId, SyncStatus.DELETED)
                .orElseThrow(() -> new ResourceNotFoundException("Video not found with id: " + videoId));

        if (!video.getTrainingSource().getChatbot().getId().equals(chatbot.getId())) {
            throw new TrainingSourceException("FORBIDDEN", "You do not own this video", HttpStatus.FORBIDDEN);
        }

        if (video.getSyncStatus() == SyncStatus.PROCESSING ||
                video.getSyncStatus() == SyncStatus.COMPLETED) {
            throw new TrainingSourceException(
                    "INVALID_STATE",
                    "Video is already " + video.getSyncStatus() + " - cannot retry",
                    HttpStatus.BAD_REQUEST
            );
        }

        video.setRetryCount(0);
        video.setSyncStatus(SyncStatus.PROCESSING);
        video.setFailureReason(null);
        video.setFailedStage(null);
        video.setLastRetryAt(OffsetDateTime.now());
        videoRepository.save(video);

        Chatbot videoChatbot = video.getTrainingSource().getChatbot();
        if (videoChatbot.getStatus() != ChatbotStatus.TRAINING) {
            videoChatbot.setStatus(ChatbotStatus.TRAINING);
            videoChatbot.setPublic(false);
            chatbotRepo.save(videoChatbot);
        }

        TrainingSource trainingSource = video.getTrainingSource();
        if (trainingSource.getSyncStatus() != SyncStatus.PROCESSING) {
            trainingSource.setSyncStatus(SyncStatus.PROCESSING);
            trainingSourceRepository.save(trainingSource);
        }

        videoIndexPublisher.publishForIndexing(List.of(video));
        log.info(
                "Manual video retry queued chatbotId={} videoId={} youtubeVideoId={} syncStatus={}",
                chatbot.getId(),
                video.getId(),
                video.getYoutubeVideoId(),
                video.getSyncStatus()
        );

        return mapToVideoResponseDTO(List.of(video)).get(0);
    }

    public List<VideoResponseDTO> mapToVideoResponseDTO(List<Video> videos) {
        return videos.stream().map(video -> VideoResponseDTO.builder()
                .videoId(video.getId())
                .sourceId(video.getTrainingSource().getId())
                .youtubeVideoId(video.getYoutubeVideoId())
                .title(video.getTitle())
                .duration(video.getDuration())
                .thumbnail(video.getThumbnailUrl())
                .syncStatus(video.getSyncStatus())
                .failureReason(isFailedVideo(video) ? video.getFailureReason() : null)
                .build()).toList();
    }

    private boolean isFailedVideo(Video video) {
        return video.getSyncStatus() == SyncStatus.FAILED || video.getSyncStatus() == SyncStatus.DEAD;
    }

    public void updateVideoStatus(String youtubeVideoId, UpdateVideoStatusRequestDTO request) {
        long startedAt = System.nanoTime();
        Video video = videoRepository.findByYoutubeVideoIdAndSyncStatusNot(youtubeVideoId, SyncStatus.DELETED)
                .orElseThrow(() -> new ResourceNotFoundException("video not found with id: " + youtubeVideoId));

        log.info(
                "Received video status update youtubeVideoId={} requestedStatus={} attemptsMade={} retryable={}",
                youtubeVideoId,
                request.getStatus(),
                request.getAttemptsMade(),
                request.getRetryable()
        );

        try {
            SyncStatus newStatus = SyncStatus.valueOf(request.getStatus());

            if (newStatus == SyncStatus.FAILED || newStatus == SyncStatus.DEAD) {
                if (request.getFailedStage() != null) {
                    try {
                        video.setFailedStage(FailedStage.valueOf(request.getFailedStage()));
                    } catch (IllegalArgumentException e) {
                        log.warn("Unknown failedStage value: {}", request.getFailedStage());
                    }
                }

                if (request.getFailureReason() != null) {
                    video.setFailureReason(request.getFailureReason());
                }

                if (request.getAttemptsMade() != null) {
                    video.setRetryCount(request.getAttemptsMade());
                }

                video.setLastRetryAt(OffsetDateTime.now());

                boolean isRetryable = request.getRetryable() == null || Boolean.TRUE.equals(request.getRetryable());

                if (!isRetryable || !video.hasRetriesLeft()) {
                    newStatus = SyncStatus.DEAD;
                    log.warn(
                            "Video {} permanently failed at stage {}. Reason: {}",
                            youtubeVideoId,
                            video.getFailedStage(),
                            video.getFailureReason()
                    );
                } else {
                    newStatus = SyncStatus.FAILED;
                    log.warn(
                            "Video {} failed (attempt {}/{}). Will retry at {}",
                            youtubeVideoId,
                            video.getRetryCount(),
                            video.getMaxRetries(),
                            video.nextRetryEligibleAt()
                    );
                }
            } else if (newStatus == SyncStatus.COMPLETED) {
                video.setFailureReason(null);
                video.setFailedStage(null);
                if (request.getDescription() != null) {
                    Chatbot chatbot = video.getTrainingSource().getChatbot();
                    var config = chatbot.getConfig();
                    if (config != null) {
                        config.setAiGeneratedDescription(request.getDescription());
                        chatbotRepo.save(chatbot);
                    }
                }
            }

            video.setSyncStatus(newStatus);
            videoRepository.save(video);
            sendVideoUpdateWebsocket(video);
            checkAndFinalizeTrainingSource(video);
            log.info(
                    "Video status update applied youtubeVideoId={} persistedStatus={} durationMs={}",
                    youtubeVideoId,
                    video.getSyncStatus(),
                    elapsedMs(startedAt)
            );
        } catch (IllegalArgumentException e) {
            throw new TrainingSourceException(
                    "INVALID_STATUS",
                    "Invalid sync status value: " + request.getStatus(),
                    HttpStatus.BAD_REQUEST
            );
        }
    }

    private void sendVideoUpdateWebsocket(Video video) {
        TrainingSource trainingSource = video.getTrainingSource();

        log.debug(
                "Sending websocket sync update chatbotId={} trainingSourceId={} videoId={} status={}",
                trainingSource.getChatbot().getId(),
                trainingSource.getId(),
                video.getId(),
                video.getSyncStatus()
        );

        SyncStatusMessageDTO videoUpdateMsg = SyncStatusMessageDTO.builder()
                .type("VIDEO_UPDATE")
                .sourceId(trainingSource.getId())
                .videoId(video.getId())
                .status(video.getSyncStatus().name())
                .errorMessage(isFailedVideo(video) ? video.getFailureReason() : null)
                .build();
        messagingTemplate.convertAndSend(
                "/topic/chatbot/" + trainingSource.getChatbot().getId() + "/sync-status",
                videoUpdateMsg
        );
    }

    private void checkAndFinalizeTrainingSource(Video video) {
        TrainingSource trainingSource = video.getTrainingSource();
        boolean allFinished = true;
        for (Video candidate : trainingSource.getVideos()) {
            SyncStatus currentStatus = candidate.getId().equals(video.getId())
                    ? video.getSyncStatus()
                    : candidate.getSyncStatus();
            if (currentStatus == SyncStatus.PROCESSING) {
                allFinished = false;
                break;
            }
        }

        if (allFinished && trainingSource.getSyncStatus() == SyncStatus.PROCESSING) {
            trainingSource.setSyncStatus(SyncStatus.COMPLETED);
            trainingSourceRepository.save(trainingSource);
            trainingSource.getChatbot().setStatus(ChatbotStatus.ACTIVE);
            trainingSource.getChatbot().setPublic(true);
            chatbotRepo.save(trainingSource.getChatbot());
            log.info(
                    "Training source ingestion completed chatbotId={} trainingSourceId={} influencerUsername={}",
                    trainingSource.getChatbot().getId(),
                    trainingSource.getId(),
                    trainingSource.getChatbot().getInfluencer().getUsername()
            );

            SyncStatusMessageDTO sourceUpdateMsg = SyncStatusMessageDTO.builder()
                    .type("SOURCE_COMPLETE")
                    .sourceId(trainingSource.getId())
                    .status(SyncStatus.COMPLETED.name())
                    .build();
            messagingTemplate.convertAndSend(
                    "/topic/chatbot/" + trainingSource.getChatbot().getId() + "/sync-status",
                    sourceUpdateMsg
            );
        }
    }

    public List<Video> getChannelVideos(String channelId, TrainingSource trainingSource) {
        long startedAt = System.nanoTime();
        List<Video> allVideos = youtubeClientService.getAllVideosFromChannel(channelId);
        List<Video> successfullySavedVideos = new ArrayList<>();

        for (Video video : allVideos) {
            if (video.getYoutubeVideoId() != null &&
                    !videoRepository.existsByYoutubeVideoIdAndSyncStatusNot(video.getYoutubeVideoId(), SyncStatus.DELETED)) {
                video.setTrainingSource(trainingSource);
                video = videoRepository.save(video);
                successfullySavedVideos.add(video);
            }
        }

        log.info(
                "Fetched channel videos for initial ingestion trainingSourceId={} channelId={} fetchedVideoCount={} savedVideoCount={} durationMs={}",
                trainingSource.getId(),
                channelId,
                allVideos.size(),
                successfullySavedVideos.size(),
                elapsedMs(startedAt)
        );
        return successfullySavedVideos;
    }

    public List<VideoResponseDTO> getAllVideosOfChatbot(Chatbot chatbot) {
        List<TrainingSource> chatbotTrainingSources = chatbot.getTrainingSources();
        List<Video> allVideosOfChatbot = new ArrayList<>();
        for (TrainingSource trainingSource : chatbotTrainingSources) {
            List<Video> videosOfSource = videoRepository.findByTrainingSourceAndSyncStatusNot(trainingSource, SyncStatus.DELETED);
            allVideosOfChatbot.addAll(videosOfSource);
        }
        return mapToVideoResponseDTO(allVideosOfChatbot);
    }

    public String getThumbnailByYoutubeVideoId(String videoId) {
        Video video = videoRepository.findByYoutubeVideoIdAndSyncStatusNot(videoId, SyncStatus.DELETED)
                .orElseThrow(() -> new ResourceNotFoundException("Video not found with id: " + videoId));
        return video.getThumbnailUrl();
    }

    private long elapsedMs(long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000;
    }
}
