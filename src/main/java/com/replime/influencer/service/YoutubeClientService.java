package com.replime.influencer.service;

import com.replime.training.entity.SyncStatus;
import com.replime.training.entity.Video;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;

import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
@Slf4j
public class YoutubeClientService {

    @Value("${youtube.api.key}")
    private String apiKey;

    private final RestTemplate restTemplate = new RestTemplate();

    public JsonNode getChannelData(String identifier) {
        long startedAt = System.nanoTime();

        String url;

        // If identifier starts with UC → it is a channelId
        if (identifier.startsWith("UC")) {
            url = "https://www.googleapis.com/youtube/v3/channels" +
                    "?part=snippet,statistics" +
                    "&id=" + identifier +
                    "&key=" + apiKey;
        }
        // Otherwise assume it's a handle
        else {
            url = "https://www.googleapis.com/youtube/v3/channels" +
                    "?part=snippet,statistics" +
                    "&forHandle=" + identifier +
                    "&key=" + apiKey;
        }

        ResponseEntity<String> response =
                restTemplate.getForEntity(url, String.class);

        try {
            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(response.getBody());
            log.info(
                    "YouTube channel lookup completed identifier={} itemCount={} durationMs={}",
                    identifier,
                    root.path("items").size(),
                    elapsedMs(startedAt)
            );
            return root;
        } catch (Exception e) {
            log.error(
                    "Failed to parse YouTube channel response identifier={} durationMs={}",
                    identifier,
                    elapsedMs(startedAt),
                    e
            );
            throw new RuntimeException("Failed to parse YouTube response", e);
        }
    }

    public String getChannelProfilePictureUrl(String identifier) {
        JsonNode channelData = getChannelData(identifier);
        JsonNode items = channelData.path("items");
        if (!items.isArray() || items.isEmpty()) {
            return null;
        }

        return extractChannelProfilePictureUrl(items.get(0));
    }

    public String extractChannelProfilePictureUrl(JsonNode channelItem) {
        if (channelItem == null || channelItem.isMissingNode()) {
            return null;
        }

        JsonNode thumbnails = channelItem.path("snippet").path("thumbnails");
        if (thumbnails.has("high")) {
            return thumbnails.path("high").path("url").asText(null);
        }
        if (thumbnails.has("medium")) {
            return thumbnails.path("medium").path("url").asText(null);
        }
        if (thumbnails.has("default")) {
            return thumbnails.path("default").path("url").asText(null);
        }
        return null;
    }

    public String extractChannelId(String url) {

        url = url.trim();

        Pattern channelPattern = Pattern.compile("/channel/(UC[\\w-]+)");
        Matcher channelMatcher = channelPattern.matcher(url);

        if (channelMatcher.find()) {
            return channelMatcher.group(1);
        }

        Pattern handlePattern = Pattern.compile("/@([\\w-]+)");
        Matcher handleMatcher = handlePattern.matcher(url);

        if (handleMatcher.find()) {
            return "@" + handleMatcher.group(1);
        }

        throw new RuntimeException("Invalid YouTube channel URL");
    }

    public String extractVideoId(String url) {
        url = url.trim();
        Pattern pattern = Pattern.compile("(?:youtube\\.com\\/(?:[^\\/]+\\/.+\\/|(?:v|e(?:mbed)?)\\/|.*[?&]v=)|youtu\\.be\\/)([^\"&?\\/\\s]{11})");
        Matcher matcher = pattern.matcher(url);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return null;
    }

    public String extractPlaylistId(String url) {
        url = url.trim();
        Pattern pattern = Pattern.compile("[?&]list=([a-zA-Z0-9_-]+)");
        Matcher matcher = pattern.matcher(url);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return null;
    }

    public String getChannelIdFromPlaylistUrl(String playlistUrl) {
        String playlistId = extractPlaylistId(playlistUrl);
        long startedAt = System.nanoTime();

        if (playlistId == null) {
            log.warn("Could not extract playlist id from url={}", playlistUrl);
            return null;
        }

        String url = "https://www.googleapis.com/youtube/v3/playlists" +
                "?part=snippet" +
                "&id=" + playlistId +
                "&key=" + apiKey;

        try {
            ResponseEntity<String> response = restTemplate.getForEntity(url, String.class);
            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(response.getBody());
            JsonNode items = root.path("items");
            if (items.isArray() && !items.isEmpty()) {
                log.info(
                        "YouTube playlist owner lookup completed playlistId={} durationMs={}",
                        playlistId,
                        elapsedMs(startedAt)
                );
                return items.get(0).path("snippet").path("channelId").asText();
            }
        } catch (Exception e) {
            log.error(
                    "YouTube playlist owner lookup failed playlistId={} durationMs={}",
                    playlistId,
                    elapsedMs(startedAt),
                    e
            );
            throw new RuntimeException("Failed to get playlist details from YouTube API", e);
        }
        return null;
    }

    public boolean isPlaylistUrlFromChannel(String playlistUrl, String expectedChannelId) {
        String channelId = getChannelIdFromPlaylistUrl(playlistUrl);
        return expectedChannelId != null && expectedChannelId.equals(channelId);
    }

    public String getChannelIdFromVideoUrl(String videoUrl) {
        String videoId = extractVideoId(videoUrl);
        long startedAt = System.nanoTime();
        if (videoId == null) {
            log.warn("Could not extract video id from url={}", videoUrl);
            return null;
        }

        String url = "https://www.googleapis.com/youtube/v3/videos" +
                "?part=snippet" +
                "&id=" + videoId +
                "&key=" + apiKey;

        try {
            ResponseEntity<String> response = restTemplate.getForEntity(url, String.class);
            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(response.getBody());
            JsonNode items = root.path("items");
            if (items.isArray() && items.size() > 0) {
                log.info(
                        "YouTube video owner lookup completed videoId={} durationMs={}",
                        videoId,
                        elapsedMs(startedAt)
                );
                return items.get(0).path("snippet").path("channelId").asText();
            }
        } catch (Exception e) {
            log.error(
                    "YouTube video owner lookup failed videoId={} durationMs={}",
                    videoId,
                    elapsedMs(startedAt),
                    e
            );
            throw new RuntimeException("Failed to get video details from YouTube API", e);
        }
        return null;
    }

    public boolean isVideoUrlFromChannel(String videoUrl, String expectedChannelId) {
        String channelId = getChannelIdFromVideoUrl(videoUrl);
        return expectedChannelId != null && expectedChannelId.equals(channelId);
    }

    public List<Video> fetchVideoDetails(List<String> videoIds) {
        long startedAt = System.nanoTime();
        List<Video> videos = new ArrayList<>();
        if (videoIds == null || videoIds.isEmpty()) return videos;

        ObjectMapper mapper = new ObjectMapper();

        // Ensure we process in batches of 50 (YouTube API limit)
        for (int i = 0; i < videoIds.size(); i += 50) {
            List<String> batch = videoIds.subList(i, Math.min(i + 50, videoIds.size()));
            String joinIds = String.join(",", batch);

            String url = "https://www.googleapis.com/youtube/v3/videos" +
                    "?part=snippet,contentDetails" +
                    "&id=" + joinIds +
                    "&key=" + apiKey;

            try {
                ResponseEntity<String> response = restTemplate.getForEntity(url, String.class);
                JsonNode root = mapper.readTree(response.getBody());
                JsonNode items = root.path("items");
                if (items.isArray()) {
                    for (JsonNode item : items) {
                        JsonNode snippet = item.path("snippet");
                        JsonNode contentDetails = item.path("contentDetails");

                        String id = item.path("id").asText();
                        String title = snippet.path("title").asText();

                        String durationIso = contentDetails.path("duration").asText("");
                        String formattedDuration = "00:00";
                        if (!durationIso.isEmpty()) {
                            long totalSeconds = java.time.Duration.parse(durationIso).getSeconds();
                            long hours = totalSeconds / 3600;
                            long minutes = (totalSeconds % 3600) / 60;
                            long seconds = totalSeconds % 60;
                            if (hours > 0) {
                                formattedDuration = String.format("%d:%02d:%02d", hours, minutes, seconds);
                            } else {
                                formattedDuration = String.format("%02d:%02d", minutes, seconds);
                            }
                        }

                        String thumbnail = "";
                        if (snippet.path("thumbnails").has("high")) {
                            thumbnail = snippet.path("thumbnails").path("high").path("url").asText();
                        } else if (snippet.path("thumbnails").has("default")) {
                            thumbnail = snippet.path("thumbnails").path("default").path("url").asText();
                        }

                        Video video = new Video();
                        video.setYoutubeVideoId(id);
                        video.setTitle(title);
                        video.setDuration(formattedDuration);
                        video.setThumbnailUrl(thumbnail);
                        video.setSyncStatus(SyncStatus.PROCESSING);
                        videos.add(video);
                    }
                }
            } catch (Exception e) {
                log.error(
                        "YouTube video details batch failed batchStart={} batchSize={} durationMs={}",
                        i,
                        batch.size(),
                        elapsedMs(startedAt),
                        e
                );
            }
        }
        log.info(
                "YouTube video details fetch completed requestedVideoCount={} fetchedVideoCount={} durationMs={}",
                videoIds.size(),
                videos.size(),
                elapsedMs(startedAt)
        );
        return videos;
    }

    public Video getVideoDetailsForEntity(String videoId) {
        List<Video> videos = fetchVideoDetails(List.of(videoId));
        return videos.isEmpty() ? null : videos.get(0);
    }

    public List<Video> getVideosFromPlaylist(String playlistId) {
        long startedAt = System.nanoTime();
        List<String> videoIds = new ArrayList<>();
        String url = "https://www.googleapis.com/youtube/v3/playlistItems" +
                "?part=contentDetails" +
                "&playlistId=" + playlistId +
                "&maxResults=50" +
                "&key=" + apiKey;

        try {
            ResponseEntity<String> response = restTemplate.getForEntity(url, String.class);
            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(response.getBody());
            JsonNode items = root.path("items");
            if (items.isArray()) {
                for (JsonNode item : items) {
                    videoIds.add(item.path("contentDetails").path("videoId").asText());
                }
            }
        } catch (Exception e) {
            log.error(
                    "YouTube playlist videos lookup failed playlistId={} durationMs={}",
                    playlistId,
                    elapsedMs(startedAt),
                    e
            );
        }
        log.info(
                "YouTube playlist videos lookup completed playlistId={} videoCount={} durationMs={}",
                playlistId,
                videoIds.size(),
                elapsedMs(startedAt)
        );
        return fetchVideoDetails(videoIds);
    }

    public List<Video> getLatestVideosFromChannel(String channelId, int maxResults) {
        long startedAt = System.nanoTime();
        List<String> videoIds = new ArrayList<>();
        if (maxResults <= 0) return new ArrayList<>();

        int limit = Math.min(maxResults, 50);

        String url = "https://www.googleapis.com/youtube/v3/search" +
                "?part=id" +
                "&channelId=" + channelId +
                "&maxResults=" + limit +
                "&order=date" +
                "&type=video" +
                "&key=" + apiKey;

        try {
            ResponseEntity<String> response = restTemplate.getForEntity(url, String.class);
            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(response.getBody());
            JsonNode items = root.path("items");
            if (items.isArray()) {
                for (JsonNode item : items) {
                    videoIds.add(item.path("id").path("videoId").asText());
                }
            }
        } catch (Exception e) {
            log.error(
                    "YouTube latest videos lookup failed channelId={} requestedMaxResults={} durationMs={}",
                    channelId,
                    maxResults,
                    elapsedMs(startedAt),
                    e
            );
        }
        log.info(
                "YouTube latest videos lookup completed channelId={} requestedMaxResults={} resolvedVideoCount={} durationMs={}",
                channelId,
                maxResults,
                videoIds.size(),
                elapsedMs(startedAt)
        );
        return fetchVideoDetails(videoIds);
    }

    public List<Video> getAllVideosFromChannel(String channelId) {
        long startedAt = System.nanoTime();
        List<String> videoIds = new ArrayList<>();
        String nextPageToken = "";
        ObjectMapper mapper = new ObjectMapper();
        
        try {
            do {
                String url = "https://www.googleapis.com/youtube/v3/search" +
                        "?part=id" +
                        "&channelId=" + channelId +
                        "&type=video" +
                        "&maxResults=50" +
                        "&key=" + apiKey;
                
                if (!nextPageToken.isEmpty()) {
                    url += "&pageToken=" + nextPageToken;
                }

                ResponseEntity<String> response = restTemplate.getForEntity(url, String.class);
                JsonNode root = mapper.readTree(response.getBody());
                JsonNode items = root.path("items");
                if (items.isArray()) {
                    for (JsonNode item : items) {
                        videoIds.add(item.path("id").path("videoId").asText());
                    }
                }
                nextPageToken = root.path("nextPageToken").asText("");
            } while (!nextPageToken.isEmpty());
        } catch (Exception e) {
            log.error(
                    "YouTube full channel video lookup failed channelId={} durationMs={}",
                    channelId,
                    elapsedMs(startedAt),
                    e
            );
        }
        log.info(
                "YouTube full channel video lookup completed channelId={} resolvedVideoCount={} durationMs={}",
                channelId,
                videoIds.size(),
                elapsedMs(startedAt)
        );
        return fetchVideoDetails(videoIds);
    }

    private long elapsedMs(long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000;
    }
}
