package com.replime.training.service;

import com.replime.chatbot.entity.Chatbot;
import com.replime.chatbot.entity.ChatbotStatus;
import com.replime.shared.exception.TrainingSourceException;
import com.replime.training.dto.TrainingSourceRequestDTO;
import com.replime.training.dto.VideoResponseDTO;
import com.replime.training.entity.SourceType;
import com.replime.training.entity.SyncStatus;
import com.replime.training.entity.TrainingSource;
import com.replime.training.entity.Video;
import com.replime.training.repo.TrainingSourceRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class TrainingSourceService {
    @Autowired
    private TrainingSourceRepository trainingSourceRepository;

    @Autowired
    private VideoService videoService;

    @Transactional
    public List<VideoResponseDTO> addTrainingSourceToChatbot(TrainingSourceRequestDTO sourceRequest, Chatbot chatbot) {
        long startedAt = System.nanoTime();
        log.info(
                "Adding training source chatbotId={} sourceType={} sourceValue={} lastN={}",
                chatbot.getId(),
                sourceRequest.getSourceType(),
                sourceRequest.getSourceValue(),
                sourceRequest.getLast_n()
        );

        TrainingSource trainingSource = TrainingSource.builder()
                .chatbot(chatbot)
                .sourceType(sourceRequest.getSourceType())
                .sourceValue(sourceRequest.getSourceValue())
                .last_n(sourceRequest.getLast_n())
                .addedAt(LocalDateTime.now())
                .syncStatus(SyncStatus.PROCESSING)
                .build();

        trainingSource = trainingSourceRepository.save(trainingSource);

        List<Video> successfullySavedVideos = videoService.fetchAndSaveVideosForTrainingSource(sourceRequest, trainingSource, chatbot);

        if (successfullySavedVideos.isEmpty()) {
            log.warn(
                    "No new videos saved for training source chatbotId={} trainingSourceId={} sourceType={} durationMs={}",
                    chatbot.getId(),
                    trainingSource.getId(),
                    sourceRequest.getSourceType(),
                    elapsedMs(startedAt)
            );
            throw new TrainingSourceException("NO_NEW_VIDEO","No videos were saved for the provided training source.", HttpStatus.OK);
        }

        trainingSource.setVideos(successfullySavedVideos);
        trainingSourceRepository.save(trainingSource);

        videoService.indexSavedVideos(successfullySavedVideos, chatbot);
        chatbot.setStatus(ChatbotStatus.TRAINING);
        chatbot.setPublic(false);
        log.info(
                "Training source added chatbotId={} trainingSourceId={} savedVideoCount={} durationMs={}",
                chatbot.getId(),
                trainingSource.getId(),
                successfullySavedVideos.size(),
                elapsedMs(startedAt)
        );
        return videoService.mapToVideoResponseDTO(successfullySavedVideos);
    }

    public void addInitialTrainingSource(Chatbot chatbot, String channelId) {
        long startedAt = System.nanoTime();
        log.info(
                "Adding initial training source chatbotId={} channelId={}",
                chatbot.getId(),
                channelId
        );
        TrainingSource trainingSource = TrainingSource.builder()
                .chatbot(chatbot)
                .sourceType(SourceType.CHANNEL)
                .sourceValue(channelId)
                .last_n(null)
                .addedAt(LocalDateTime.now())
                .syncStatus(SyncStatus.PROCESSING)
                .build();
        trainingSource = trainingSourceRepository.save(trainingSource);

        List<Video> channelVideos = videoService.getChannelVideos(channelId,trainingSource);
        trainingSource.setVideos(channelVideos);
        trainingSourceRepository.save(trainingSource);
        chatbot.setStatus(ChatbotStatus.TRAINING);
        chatbot.setPublic(false);
        videoService.indexSavedVideos(channelVideos, chatbot);
        log.info(
                "Initial training source added chatbotId={} trainingSourceId={} fetchedVideoCount={} durationMs={}",
                chatbot.getId(),
                trainingSource.getId(),
                channelVideos.size(),
                elapsedMs(startedAt)
        );
    }

    public int getTotalNumberOfVideosOfChatbot(UUID id) {
        List<TrainingSource> trainingSources = trainingSourceRepository.findByChatbotId(id);
        int totalNumberOfVideosOfChatbot = 0;
        for (TrainingSource trainingSource : trainingSources) {
            totalNumberOfVideosOfChatbot += trainingSource.getVideos().size();
        }
        return totalNumberOfVideosOfChatbot;
    }

    private long elapsedMs(long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000;
    }
}
