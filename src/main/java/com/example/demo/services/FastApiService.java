package com.example.demo.services;

import com.example.demo.dtos.DeleteVideoRequestDTO;
import com.example.demo.dtos.internal.AnalyticsProcessRequestDTO;
import com.example.demo.dtos.internal.AnalyticsProcessResponseDTO;
import com.example.demo.dtos.internal.BotQueryRequestDTO;
import com.example.demo.dtos.internal.BotQueryResponseDTO;
import com.example.demo.dtos.internal.VideoIndexRequestDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class FastApiService {

    private final WebClient webClient;
    @Value("${fastapi.token}")
    private String X_TOKEN;
    public FastApiService(WebClient.Builder builder) {
        this.webClient = builder.baseUrl("http://localhost:8000/ai").build();
    }

    public Map<String, Object> callFastApi() {
        long startedAt = System.nanoTime();
        try {
            Map<String, Object> response = webClient.get()
                    .uri("/api/v1/health/")
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();
            log.info(
                    "FastAPI health check completed durationMs={} responseKeys={}",
                    elapsedMs(startedAt),
                    response != null ? response.keySet() : List.of()
            );
            return response;
        } catch (RuntimeException ex) {
            log.error("FastAPI health check failed durationMs={}", elapsedMs(startedAt), ex);
            throw ex;
        }
    }

    public Map<String, Object> deleteVideoChunks(DeleteVideoRequestDTO deleteVideoRequestDTO) {
        long startedAt = System.nanoTime();
        try {
            Map<String, Object> response = webClient.method(org.springframework.http.HttpMethod.DELETE)
                    .uri("/delete/video")
                    .header("X-INTERNAL-TOKEN", X_TOKEN)
                    .bodyValue(deleteVideoRequestDTO)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();
            log.info(
                    "FastAPI delete video chunks completed chatbotId={} youtubeVideoId={} durationMs={} deletedChunks={}",
                    deleteVideoRequestDTO.getChatbotId(),
                    deleteVideoRequestDTO.getYoutubeVideoId(),
                    elapsedMs(startedAt),
                    response != null ? response.get("deleted_chunks") : null
            );
            return response;
        } catch (RuntimeException ex) {
            log.error(
                    "FastAPI delete video chunks failed chatbotId={} youtubeVideoId={} durationMs={}",
                    deleteVideoRequestDTO.getChatbotId(),
                    deleteVideoRequestDTO.getYoutubeVideoId(),
                    elapsedMs(startedAt),
                    ex
            );
            throw ex;
        }
    }

    public void indexVideos(VideoIndexRequestDTO videoIndexRequestDTO) {
        long startedAt = System.nanoTime();

        webClient.post()
                .uri("/ingest/videos")
                .header("X-INTERNAL-TOKEN", X_TOKEN)
                .bodyValue(videoIndexRequestDTO)
                .retrieve()
                .bodyToMono(Void.class)
                .doOnSuccess(ignored -> log.info(
                        "FastAPI ingestion accepted chatbotId={} videoCount={} durationMs={}",
                        videoIndexRequestDTO.getChatbotId(),
                        videoIndexRequestDTO.getVideos() != null ? videoIndexRequestDTO.getVideos().size() : 0,
                        elapsedMs(startedAt)
                ))
                .doOnError(error -> log.error(
                        "FastAPI ingestion failed chatbotId={} videoCount={} durationMs={}",
                        videoIndexRequestDTO.getChatbotId(),
                        videoIndexRequestDTO.getVideos() != null ? videoIndexRequestDTO.getVideos().size() : 0,
                        elapsedMs(startedAt),
                        error
                ))
                .subscribe();
    }

    public BotQueryResponseDTO processChat(BotQueryRequestDTO botQueryRequestDTO) {
        long startedAt = System.nanoTime();
        try {
            BotQueryResponseDTO response = webClient.post()
                    .uri("/chat/process")
                    .header("X-INTERNAL-TOKEN", X_TOKEN)
                    .bodyValue(botQueryRequestDTO)
                    .retrieve()
                    .bodyToMono(BotQueryResponseDTO.class)
                    .block();
            log.info(
                    "FastAPI chat processed chatbotId={} firstMessage={} durationMs={} responseMessageId={}",
                    botQueryRequestDTO.getChatbotId(),
                    botQueryRequestDTO.getFirstMessage(),
                    elapsedMs(startedAt),
                    response != null ? response.getMessageId() : null
            );
            return response;
        } catch (RuntimeException ex) {
            log.error(
                    "FastAPI chat processing failed chatbotId={} firstMessage={} durationMs={}",
                    botQueryRequestDTO.getChatbotId(),
                    botQueryRequestDTO.getFirstMessage(),
                    elapsedMs(startedAt),
                    ex
            );
            throw ex;
        }
    }

    public AnalyticsProcessResponseDTO processAnalytics(AnalyticsProcessRequestDTO analyticsProcessRequestDTO) {
        long startedAt = System.nanoTime();
        try {
            AnalyticsProcessResponseDTO response = webClient.post()
                    .uri("/analytics/process")
                    .header("X-INTERNAL-TOKEN", X_TOKEN)
                    .bodyValue(analyticsProcessRequestDTO)
                    .retrieve()
                    .bodyToMono(AnalyticsProcessResponseDTO.class)
                    .block();
            log.info(
                    "FastAPI analytics processed chatbotId={} questionCount={} durationMs={}",
                    analyticsProcessRequestDTO.getChatbotId(),
                    analyticsProcessRequestDTO.getQuestions() != null ? analyticsProcessRequestDTO.getQuestions().size() : 0,
                    elapsedMs(startedAt)
            );
            return response;
        } catch (RuntimeException ex) {
            log.error(
                    "FastAPI analytics processing failed chatbotId={} questionCount={} durationMs={}",
                    analyticsProcessRequestDTO.getChatbotId(),
                    analyticsProcessRequestDTO.getQuestions() != null ? analyticsProcessRequestDTO.getQuestions().size() : 0,
                    elapsedMs(startedAt),
                    ex
            );
            throw ex;
        }
    }

    private long elapsedMs(long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000;
    }
}
