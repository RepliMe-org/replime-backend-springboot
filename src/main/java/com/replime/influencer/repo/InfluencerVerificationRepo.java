package com.replime.influencer.repo;

import io.micrometer.observation.ObservationFilter;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.replime.influencer.entity.InfluencerVerification;
import com.replime.influencer.entity.VerificationStatus;
import com.replime.user.entity.User;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface InfluencerVerificationRepo extends JpaRepository<InfluencerVerification, UUID> {
    Optional<InfluencerVerification> findByUserAndStatusIn(User user, List<VerificationStatus> statuses);

    List<InfluencerVerification> findAllByUser(User user);

    InfluencerVerification findByChannelId(String channelId);

    InfluencerVerification findByUser(User influencer);

    // Batched lookup for a list of influencers (avoids one query per chatbot
    // when mapping a list, e.g. the public chatbot listing).
    List<InfluencerVerification> findAllByUserIn(List<User> users);
}
