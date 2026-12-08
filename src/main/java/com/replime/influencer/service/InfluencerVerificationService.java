package com.replime.influencer.service;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.replime.chatbot.service.ChatbotService;
import com.replime.influencer.dto.ResponseVerificationDTO;
import com.replime.influencer.entity.InfluencerVerification;
import com.replime.influencer.entity.VerificationStatus;
import com.replime.influencer.repo.InfluencerVerificationRepo;
import com.replime.shared.exception.VerificationException;
import com.replime.user.entity.Role;
import com.replime.user.entity.User;
import com.replime.user.security.JwtService;
import com.fasterxml.jackson.databind.JsonNode;

import jakarta.transaction.Transactional;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class InfluencerVerificationService {
    @Autowired
    private JwtService jwtService;

    @Autowired
    private YoutubeClientService youtubeClientService;
    @Autowired
    private InfluencerVerificationRepo influencerVerificationRepo;

    @Autowired
    private ChatbotService chatbotService;

    @Transactional
    public ResponseVerificationDTO requestVerification(String channelUrl, String token) {
        long startedAt = System.nanoTime();
        User user = jwtService.extractUser(token);
        log.info(
                "Verification request started userId={} email={} channelUrl={}",
                user.getId(),
                user.getEmail(),
                channelUrl
        );

        // Check if user already has a pending or verified request
        Optional<InfluencerVerification> existingOpt =
                influencerVerificationRepo.findByUserAndStatusIn(
                        user,
                        List.of(VerificationStatus.PENDING, VerificationStatus.VERIFIED)
                );

        if (existingOpt.isPresent()) {
                if (!existingOpt.get().getChannelUrl().equals(channelUrl)) {
                        log.warn(
                                "Verification request rejected due to different pending channel userId={} email={} requestedChannelUrl={} existingChannelUrl={}",
                                user.getId(),
                                user.getEmail(),
                                channelUrl,
                                existingOpt.get().getChannelUrl()
                        );
                        throw new VerificationException(
                                "You have already requested verification for different channel."
                        );
                }
            InfluencerVerification existing = existingOpt.get();

            if (existing.getStatus() == VerificationStatus.PENDING) {

                // Generate new token
                ResponseVerificationDTO newToken = generateVerificationToken();

                // Update existing record
                existing.setVerificationToken(newToken.getVerificationToken());
                existing.setTokenExpirationAt(newToken.getExpirationDateAt());
                refreshAvatarUrl(existing);

                influencerVerificationRepo.save(existing);
                log.info(
                        "Verification token refreshed userId={} email={} channelId={} durationMs={}",
                        user.getId(),
                        user.getEmail(),
                        existing.getChannelId(),
                        elapsedMs(startedAt)
                );

                return newToken;  // return new token to user
            }

            if (existing.getStatus() == VerificationStatus.VERIFIED) {
                log.warn(
                        "Verification request rejected because user is already verified userId={} email={}",
                        user.getId(),
                        user.getEmail()
                );
                throw new VerificationException(
                        "You are already verified."
                );
            }
        }

        String identifier = youtubeClientService.extractChannelId(channelUrl);

        JsonNode channelData = youtubeClientService.getChannelData(identifier);

        JsonNode items = channelData.get("items");

        if (items == null || items.isEmpty()) {
            throw new VerificationException("Channel not found");
        }

        String actualChannelId = items.get(0).path("id").asText();
        String handle = items.get(0).path("snippet").path("customUrl").asText();
        String avatarUrl = youtubeClientService.extractChannelProfilePictureUrl(items.get(0));

        InfluencerVerification isFoundChannel = influencerVerificationRepo.findByChannelId(actualChannelId);
        if (isFoundChannel != null){
            log.warn(
                    "Verification request rejected because channel already exists channelId={} userId={} email={}",
                    actualChannelId,
                    user.getId(),
                    user.getEmail()
            );
            throw new VerificationException(
                    "This channel requested verification before."
            );
        }

        JsonNode statistics = items.get(0).get("statistics");

        long subscriberCount = statistics.get("subscriberCount").asLong();

        long threshold = -1;

        if (subscriberCount < threshold) {
            throw new VerificationException(
                    "Minimum required subscribers: " + threshold +
                            ". Your channel currently has: " + subscriberCount
            );
        }

        ResponseVerificationDTO verificationTokenAndExpiry = generateVerificationToken();

        InfluencerVerification verification = InfluencerVerification.builder()
                .user(user)
                .channelId(actualChannelId)
                .handle(handle)
                .channelUrl(channelUrl)
                .avatarUrl(avatarUrl)
                .subscriberCount(subscriberCount)
                .verificationToken(verificationTokenAndExpiry.getVerificationToken())
                .tokenExpirationAt(verificationTokenAndExpiry.getExpirationDateAt())
                .status(VerificationStatus.PENDING)
                .requestedAt(LocalDateTime.now())
                .build();

        influencerVerificationRepo.save(verification);
        verificationTokenAndExpiry.setMessage("Verification Requested Successfully!");
        log.info(
                "Verification request created userId={} email={} channelId={} handle={} subscriberCount={} durationMs={}",
                user.getId(),
                user.getEmail(),
                actualChannelId,
                handle,
                subscriberCount,
                elapsedMs(startedAt)
        );
        return verificationTokenAndExpiry;
    }

    private ResponseVerificationDTO generateVerificationToken() {

        LocalDateTime expirationDate = LocalDateTime.now().plus(1, ChronoUnit.HOURS);

        byte[] randomBytes = new byte[24]; // 192 bits
        new SecureRandom().nextBytes(randomBytes);
        String verificationToken = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(randomBytes);


        return ResponseVerificationDTO.builder()
                .verificationToken(verificationToken)
                .expirationDateAt(expirationDate)
                .build();
    }

    private void refreshAvatarUrl(InfluencerVerification verification) {
        String channelIdentifier = verification.getChannelId() != null
                ? verification.getChannelId()
                : verification.getHandle();
        if (channelIdentifier == null || channelIdentifier.isBlank()) {
            return;
        }

        String avatarUrl = youtubeClientService.getChannelProfilePictureUrl(channelIdentifier);
        if (avatarUrl != null && !avatarUrl.isBlank()) {
            verification.setAvatarUrl(avatarUrl);
        }
    }

    @Transactional
    public ResponseVerificationDTO confirmVerification(String token) {
        long startedAt = System.nanoTime();
        User user = jwtService.extractUser(token);
        log.info(
                "Verification confirmation started userId={} email={}",
                user.getId(),
                user.getEmail()
        );


        InfluencerVerification verification =
                influencerVerificationRepo
                        .findByUserAndStatusIn(user, List.of(VerificationStatus.PENDING))
                        .orElseThrow(() ->
                                new VerificationException("No pending verification found."));

        if (verification.getTokenExpirationAt().isBefore(LocalDateTime.now())) {

            ResponseVerificationDTO newToken = generateVerificationToken();
            newToken.setMessage("Previous token expired. New token generated.");
            verification.setVerificationToken(newToken.getVerificationToken());
            verification.setTokenExpirationAt(newToken.getExpirationDateAt());
            verification.setRequestedAt(LocalDateTime.now());
            influencerVerificationRepo.save(verification);
            log.info(
                    "Verification token regenerated after expiration userId={} email={} channelId={} durationMs={}",
                    user.getId(),
                    user.getEmail(),
                    verification.getChannelId(),
                    elapsedMs(startedAt)
            );
            return newToken;
        }

//        JsonNode channelData =
//                youtubeClientService.getChannelData(verification.getChannelId());
//
//        String description = channelData
//                .get("items")
//                .get(0)
//                .get("snippet")
//                .get("description")
//                .asText();
//
//        System.out.println(description);
//
//        String expected = verification.getVerificationToken();

//        if (!description.contains(expected)) {
//            throw new VerificationException("Verification token not found.");
//        }

        verification.setStatus(VerificationStatus.VERIFIED);
        verification.setVerifiedAt(LocalDateTime.now());

        user.setRole(Role.INFLUENCER);
        chatbotService.createChatbot(user);
        log.info(
                "Verification confirmed userId={} email={} channelId={} durationMs={}",
                user.getId(),
                user.getEmail(),
                verification.getChannelId(),
                elapsedMs(startedAt)
        );
        return ResponseVerificationDTO.builder()
                .message("Influencer Verification Confirmed")
                .build();
    }

    private long elapsedMs(long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000;
    }
}
