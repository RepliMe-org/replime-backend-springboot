package com.example.demo.configs.seeders;

import com.example.demo.entities.AnalyticsReport;
import com.example.demo.entities.ChatSession;
import com.example.demo.entities.Chatbot;
import com.example.demo.entities.ChatbotCategory;
import com.example.demo.entities.ChatbotConfig;
import com.example.demo.entities.InfluencerVerification;
import com.example.demo.entities.Message;
import com.example.demo.entities.MessageClass;
import com.example.demo.entities.MessageSource;
import com.example.demo.entities.TrainingSource;
import com.example.demo.entities.User;
import com.example.demo.entities.Video;
import com.example.demo.entities.utils.AuthProvider;
import com.example.demo.entities.utils.ChatSessionStatus;
import com.example.demo.entities.utils.ChatbotStatus;
import com.example.demo.entities.utils.Formality;
import com.example.demo.entities.utils.MessageIntent;
import com.example.demo.entities.utils.MessageSender;
import com.example.demo.entities.utils.MessageStatus;
import com.example.demo.entities.utils.Role;
import com.example.demo.entities.utils.SourceType;
import com.example.demo.entities.utils.SyncStatus;
import com.example.demo.entities.utils.Tone;
import com.example.demo.entities.utils.Verbosity;
import com.example.demo.entities.utils.VerificationStatus;
import com.example.demo.repos.AnalyticsReportRepo;
import com.example.demo.repos.ChatSessionRepo;
import com.example.demo.repos.ChatbotCategoryRepo;
import com.example.demo.repos.ChatbotRepo;
import com.example.demo.repos.InfluencerVerificationRepo;
import com.example.demo.repos.MessageClassRepo;
import com.example.demo.repos.MessageRepo;
import com.example.demo.repos.MessageSourceRepo;
import com.example.demo.repos.TrainingSourceRepository;
import com.example.demo.repos.UserRepo;
import com.example.demo.repos.VideoRepository;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@Order(2)
@Transactional
public class RealChannelShowcaseSeeder implements Seeder {

    private final UserRepo userRepo;
    private final ChatbotRepo chatbotRepo;
    private final ChatbotCategoryRepo categoryRepo;
    private final MessageClassRepo messageClassRepo;
    private final InfluencerVerificationRepo influencerVerificationRepo;
    private final TrainingSourceRepository trainingSourceRepository;
    private final VideoRepository videoRepository;
    private final ChatSessionRepo chatSessionRepo;
    private final MessageRepo messageRepo;
    private final MessageSourceRepo messageSourceRepo;
    private final AnalyticsReportRepo analyticsReportRepo;
    private final PasswordEncoder passwordEncoder;

    public RealChannelShowcaseSeeder(
            UserRepo userRepo,
            ChatbotRepo chatbotRepo,
            ChatbotCategoryRepo categoryRepo,
            MessageClassRepo messageClassRepo,
            InfluencerVerificationRepo influencerVerificationRepo,
            TrainingSourceRepository trainingSourceRepository,
            VideoRepository videoRepository,
            ChatSessionRepo chatSessionRepo,
            MessageRepo messageRepo,
            MessageSourceRepo messageSourceRepo,
            AnalyticsReportRepo analyticsReportRepo,
            PasswordEncoder passwordEncoder
    ) {
        this.userRepo = userRepo;
        this.chatbotRepo = chatbotRepo;
        this.categoryRepo = categoryRepo;
        this.messageClassRepo = messageClassRepo;
        this.influencerVerificationRepo = influencerVerificationRepo;
        this.trainingSourceRepository = trainingSourceRepository;
        this.videoRepository = videoRepository;
        this.chatSessionRepo = chatSessionRepo;
        this.messageRepo = messageRepo;
        this.messageSourceRepo = messageSourceRepo;
        this.analyticsReportRepo = analyticsReportRepo;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void seed() {
        Map<String, ChatbotCategory> categoriesByName = categoryRepo.findAll()
                .stream()
                .collect(Collectors.toMap(
                        ChatbotCategory::getName,
                        Function.identity(),
                        (existing, duplicate) -> existing
                ));

        Map<String, MessageClass> messageClassesByKey = messageClassRepo.findAll()
                .stream()
                .collect(Collectors.toMap(
                        messageClass -> classKey(messageClass.getCategory().getName(), messageClass.getName()),
                        Function.identity(),
                        (existing, duplicate) -> existing
                ));

        User admin = upsertLocalUser("Seed Admin", "admin.seed@replime.local", Role.ADMIN);
        User viewer = upsertLocalUser("Seed Viewer", "viewer.seed@replime.local", Role.USER);
        User analyst = upsertLocalUser("Seed Analyst", "analyst.seed@replime.local", Role.USER);

        Map<String, BotContext> bots = new LinkedHashMap<>();
        for (ChannelSeedSpec spec : channelSpecs()) {
            bots.put(spec.key(), upsertChannel(spec, categoriesByName, messageClassesByKey));
        }

        seedSessions(viewer, analyst, bots);
        seedAnalytics(bots.get("hello_interview"), helloInterviewReports());
        seedAnalytics(bots.get("dupamicaffeine"), dupamicaffeineReports());
        seedAnalytics(bots.get("yehia_radwan"), yehiaReports());
        seedAnalytics(bots.get("nabil_alawadi"), nabilReports());
        seedAnalytics(bots.get("matt_davella"), mattReports());

        System.out.println("Seeded real-channel showcase data with email-as-password accounts.");
    }

    private User upsertLocalUser(String name, String email, Role role) {
        User user = userRepo.findByEmail(email).orElseGet(User::new);
        user.setName(name);
        user.setEmail(email);
        user.setRole(role);
        user.setProvider(AuthProvider.LOCAL);
        if (user.getPassword() == null || !passwordEncoder.matches(email, user.getPassword())) {
            user.setPassword(passwordEncoder.encode(email));
        }
        return userRepo.save(user);
    }

    private BotContext upsertChannel(
            ChannelSeedSpec spec,
            Map<String, ChatbotCategory> categoriesByName,
            Map<String, MessageClass> messageClassesByKey
    ) {
        User influencer = upsertLocalUser(spec.ownerName(), spec.ownerEmail(), Role.INFLUENCER);
        upsertVerification(influencer, spec);

        ChatbotCategory category = categoriesByName.get(spec.categoryName());
        if (category == null) {
            throw new IllegalStateException("Missing category for seeding: " + spec.categoryName());
        }

        Chatbot chatbot = chatbotRepo.findByInfluencerId(influencer.getId());
        if (chatbot == null) {
            chatbot = Chatbot.builder()
                    .influencer(influencer)
                    .status(ChatbotStatus.ACTIVE)
                    .createdAt(LocalDateTime.now().minusDays(20))
                    .build();
        }

        chatbot.setInfluencer(influencer);
        chatbot.setStatus(ChatbotStatus.ACTIVE);
        chatbot.setPublic(true);
        chatbot.setCategory(category);
        if (chatbot.getCreatedAt() == null) {
            chatbot.setCreatedAt(LocalDateTime.now().minusDays(20));
        }

        ChatbotConfig config = chatbot.getConfig();
        if (config == null) {
            config = ChatbotConfig.builder().build();
        }
        config.setChatbot(chatbot);
        config.setName(spec.chatbotName());
        config.setDescription(spec.description());
        config.setAiGeneratedDescription(spec.aiDescription());
        config.setGreetingMessage(spec.greeting());
        config.setTalkLikeMe(false);
        config.setTone(spec.tone());
        config.setVerbosity(spec.verbosity());
        config.setFormality(spec.formality());
        config.setFetchChannel(true);
        if (config.getCreatedAt() == null) {
            config.setCreatedAt(LocalDateTime.now().minusDays(19));
        }
        chatbot.setConfig(config);

        chatbot.setMessageClasses(spec.messageClasses().stream()
                .map(className -> {
                    MessageClass messageClass = messageClassesByKey.get(classKey(spec.categoryName(), className));
                    if (messageClass == null) {
                        throw new IllegalStateException("Missing message class: " + spec.categoryName() + " / " + className);
                    }
                    return messageClass;
                })
                .collect(Collectors.toSet()));

        chatbot = chatbotRepo.save(chatbot);

        TrainingSource source = upsertTrainingSource(chatbot, spec);
        Map<String, Video> videos = new HashMap<>();
        for (VideoSeedSpec videoSpec : spec.videos()) {
            videos.put(videoSpec.alias(), upsertVideo(source, videoSpec));
        }

        Map<String, MessageClass> assignedClasses = chatbot.getMessageClasses()
                .stream()
                .collect(Collectors.toMap(MessageClass::getName, Function.identity()));

        return new BotContext(chatbot, assignedClasses, videos);
    }

    private void upsertVerification(User influencer, ChannelSeedSpec spec) {
        InfluencerVerification verification = influencerVerificationRepo.findByUser(influencer);
        if (verification == null) {
            verification = InfluencerVerification.builder().user(influencer).build();
        }

        verification.setChannelId(spec.channelId());
        verification.setHandle(spec.handle());
        verification.setChannelUrl(spec.channelUrl());
        verification.setAvatarUrl(spec.avatarUrl());
        verification.setSubscriberCount(spec.subscriberCount());
        verification.setVerificationToken("seeded-" + spec.key());
        verification.setStatus(VerificationStatus.VERIFIED);
        if (verification.getRequestedAt() == null) {
            verification.setRequestedAt(LocalDateTime.now().minusDays(30));
        }
        if (verification.getVerifiedAt() == null) {
            verification.setVerifiedAt(LocalDateTime.now().minusDays(29));
        }
        if (verification.getTokenExpirationAt() == null) {
            verification.setTokenExpirationAt(LocalDateTime.now().plusDays(365));
        }
        influencerVerificationRepo.save(verification);
    }

    private TrainingSource upsertTrainingSource(Chatbot chatbot, ChannelSeedSpec spec) {
        List<TrainingSource> sources = trainingSourceRepository.findByChatbotId(chatbot.getId());
        for (TrainingSource existing : sources) {
            if (spec.channelUrl().equals(existing.getSourceValue())) {
                existing.setSourceType(SourceType.CHANNEL);
                existing.setSyncStatus(SyncStatus.COMPLETED);
                if (existing.getAddedAt() == null) {
                    existing.setAddedAt(LocalDateTime.now().minusDays(18));
                }
                return trainingSourceRepository.save(existing);
            }
        }

        return trainingSourceRepository.save(TrainingSource.builder()
                .chatbot(chatbot)
                .sourceType(SourceType.CHANNEL)
                .sourceValue(spec.channelUrl())
                .syncStatus(SyncStatus.COMPLETED)
                .addedAt(LocalDateTime.now().minusDays(18))
                .build());
    }

    private Video upsertVideo(TrainingSource source, VideoSeedSpec spec) {
        Video video = videoRepository.findByYoutubeVideoIdAndSyncStatusNot(spec.youtubeVideoId(), SyncStatus.DELETED)
                .orElseGet(Video::new);

        video.setTrainingSource(source);
        video.setYoutubeVideoId(spec.youtubeVideoId());
        video.setTitle(spec.title());
        video.setDuration(spec.duration());
        video.setTotalChunks(spec.totalChunks());
        video.setThumbnailUrl(spec.thumbnailUrl());
        video.setSyncStatus(SyncStatus.COMPLETED);
        video.setProcessedAt(spec.processedAt());
        video.setFailedStage(null);
        video.setFailureReason(null);
        video.setRetryCount(0);
        video.setMaxRetries(3);
        video.setLastRetryAt(null);
        return videoRepository.save(video);
    }

    private void seedSessions(User viewer, User analyst, Map<String, BotContext> bots) {
        LocalDateTime base = LocalDateTime.now().minusDays(10);

        seedSessionIfMissing(
                viewer,
                bots.get("hello_interview"),
                new SessionSeedSpec(
                        "Designing ChatGPT in an Interview",
                        base,
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "How would you design ChatGPT in a system design interview?",
                                        "System Design",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusMinutes(2),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                I would break it into a few clear layers: request handling, conversation memory, retrieval, model inference, and safety/monitoring.

                                                ```mermaid
                                                flowchart LR
                                                    U[User] --> API[API Gateway]
                                                    API --> ORCH[Conversation Orchestrator]
                                                    ORCH --> MEM[Session Store]
                                                    ORCH --> RET[Retrieval Layer]
                                                    ORCH --> LLM[Model Inference]
                                                    LLM --> SAFE[Safety Filters]
                                                    SAFE --> U
                                                ```

                                                A practical API shape could look like:

                                                ```json
                                                {
                                                  "session_id": "abc123",
                                                  "message": "Explain CAP theorem",
                                                  "context_limit": 10
                                                }
                                                ```

                                                In an interview, I would explicitly call out latency budgets, caching, rate limiting, and observability because those usually separate a good answer from a great one.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusMinutes(3),
                                        base.plusMinutes(3),
                                        List.of("design-chatgpt")
                                ),
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "Where does CAP theorem matter the most in that answer?",
                                        "Problem Solving",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusMinutes(6),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                CAP matters when you discuss distributed state such as chat history, vector lookups, and replicated queues. In the interview, I would frame it like this:

                                                - if the system must stay responsive during partitions, you often bias toward availability in some components
                                                - if correctness of shared state is critical, you may prefer stronger consistency in narrower parts of the design
                                                - the important part is showing that different subsystems can make different tradeoffs

                                                That usually leads to a more nuanced and realistic answer than treating the whole platform as one CAP decision.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusMinutes(7),
                                        base.plusMinutes(7),
                                        List.of("cap-theorem")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("yehia_radwan"),
                new SessionSeedSpec(
                        "Choosing a New Phone",
                        base.plusDays(1),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "I want a quick comparison between the recent Huawei return and the Realme phone mention. What should I focus on?",
                                        "Product Review",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(1).plusMinutes(2),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                Start with the decision points that actually change the day-to-day experience:

                                                | Focus | Huawei comeback angle | Realme comparison angle |
                                                | --- | --- | --- |
                                                | Ecosystem | Brand return and local market confidence | Value and competition pressure |
                                                | Camera / display | Usually part of the premium conversation | Often judged on price-to-spec balance |
                                                | Practical value | Depends on pricing and availability | Depends on whether it beats nearby rivals |

                                                If you are buying, the smartest filter is not hype, it is whether the price matches the features you actually care about.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(1).plusMinutes(3),
                                        base.plusDays(1).plusMinutes(3),
                                        List.of("huawei-return", "realme-review")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                viewer,
                bots.get("dupamicaffeine"),
                new SessionSeedSpec(
                        "Resetting Negative Thoughts",
                        base.plusDays(2),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "How can I interrupt negative thought loops in a practical way?",
                                        "Self-Reflection",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(2).plusMinutes(2),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                A practical reset usually starts with noticing the thought before you obey it. Then you slow it down, name it, and replace it with a more honest interpretation.

                                                ```mermaid
                                                flowchart LR
                                                    A[Notice the thought] --> B[Name it clearly]
                                                    B --> C[Test if it is fully true]
                                                    C --> D[Rewrite it realistically]
                                                    D --> E[Take one small action]
                                                ```

                                                The key is not forcing positivity. It is moving from distortion to clarity, then proving the new thought with one small behavior.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(2).plusMinutes(3),
                                        base.plusDays(2).plusMinutes(3),
                                        List.of("big-impact", "quality-thoughts")
                                ),
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "What daily habit would make that easier?",
                                        "Daily Habits",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(2).plusMinutes(6),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                Keep it small enough that you cannot dodge it:

                                                1. write one recurring negative thought
                                                2. rewrite it in one balanced sentence
                                                3. take one action that supports the balanced version

                                                Repetition matters more than intensity here. The habit works because it trains your interpretation, not because it feels dramatic.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(2).plusMinutes(7),
                                        base.plusDays(2).plusMinutes(7),
                                        List.of("quality-thoughts")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("antidote"),
                new SessionSeedSpec(
                        "Applying Book Lessons",
                        base.plusDays(3),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "What is the best way to actually apply a book summary instead of just enjoying it?",
                                        "Practical Advice",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(3).plusMinutes(2),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                The useful move is to extract one principle and one behavior, not ten ideas and zero action.

                                                A simple pattern is:
                                                - pick one idea that feels immediately relevant
                                                - convert it into one visible behavior
                                                - track it for a week before adding anything else

                                                That turns a summary from inspiration into change.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(3).plusMinutes(3),
                                        base.plusDays(3).plusMinutes(3),
                                        List.of("millionaire-mind", "seven-habits")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("antidote"),
                new SessionSeedSpec(
                        "Atomic Habits and Small Changes",
                        base.plusDays(21),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "Explain Atomic Habits in a simple way. Why do very small actions matter so much?",
                                        "Concept Explanation",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(21).plusMinutes(1),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                The core idea is that small actions repeat faster than big promises.

                                                A tiny action matters because:
                                                - it is easier to repeat
                                                - repetition builds identity
                                                - identity makes consistency feel more natural

                                                Atomic Habits is less about one dramatic day and more about the direction created by daily behavior.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(21).plusMinutes(2),
                                        base.plusDays(21).plusMinutes(2),
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "What daily habit should I start with if I want better discipline?",
                                        "Daily Habits",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(21).plusMinutes(4),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                Start with a habit that is almost too small to refuse.

                                                For example:
                                                - read one page
                                                - write one line
                                                - walk for five minutes

                                                The first goal is not impressive discipline. The first goal is becoming the kind of person who returns every day.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(21).plusMinutes(5),
                                        base.plusDays(21).plusMinutes(5),
                                        List.of()
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("antidote"),
                new SessionSeedSpec(
                        "Psychology of Money and Patience",
                        base.plusDays(22),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "What mindset shift from The Psychology of Money helps most with saving and investing?",
                                        "Mindset Shift",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(22).plusMinutes(1),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                One of the biggest shifts is understanding that good money decisions are often more about behavior than intelligence.

                                                The practical mindset change is:
                                                - stop chasing quick proof
                                                - respect patience
                                                - treat emotional control as part of wealth building

                                                A calm investor often beats a clever but reactive one.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(22).plusMinutes(2),
                                        base.plusDays(22).plusMinutes(2),
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "Give me practical advice for avoiding bad money decisions when I feel fear.",
                                        "Practical Advice",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(22).plusMinutes(4),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                Before a fear-based decision, slow the process down.

                                                Try this:
                                                - write the decision clearly
                                                - name the emotion behind it
                                                - wait before acting
                                                - ask whether the move still makes sense in one year

                                                Practical advice becomes useful when it protects you from temporary emotion.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(22).plusMinutes(5),
                                        base.plusDays(22).plusMinutes(5),
                                        List.of()
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("antidote"),
                new SessionSeedSpec(
                        "Human Nature and Reading People",
                        base.plusDays(23),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "From The Laws of Human Nature, how can I understand why people react emotionally?",
                                        "Concept Explanation",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(23).plusMinutes(1),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                A useful explanation is that people often react from ego, fear, insecurity, or hidden pain before they react from logic.

                                                Understanding human nature means noticing:
                                                - what seems to trigger the reaction
                                                - what need may sit underneath it
                                                - what pattern keeps repeating

                                                This helps you read behavior with more clarity and less personal confusion.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(23).plusMinutes(2),
                                        base.plusDays(23).plusMinutes(2),
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "How can I do self reflection when I keep blaming other people?",
                                        "Self-Reflection",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(23).plusMinutes(4),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                Start by asking questions that bring your own pattern into view:

                                                - what exactly hurt me
                                                - what story did I build around it
                                                - what part of this reaction belongs to my own fear or ego

                                                Self reflection is not taking all the blame. It is taking honest responsibility for your side of the pattern.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(23).plusMinutes(5),
                                        base.plusDays(23).plusMinutes(5),
                                        List.of()
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("antidote"),
                new SessionSeedSpec(
                        "Seven Habits and Priorities",
                        base.plusDays(24),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "What practical advice from The 7 Habits helps me manage priorities better?",
                                        "Practical Advice",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(24).plusMinutes(1),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                One of the most useful lessons is to act from importance, not just urgency.

                                                Practical advice:
                                                - decide your main priorities before the day becomes noisy
                                                - protect time for meaningful work
                                                - stop rewarding constant reaction

                                                Better priorities usually come from clearer intention, not more pressure.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(24).plusMinutes(2),
                                        base.plusDays(24).plusMinutes(2),
                                        List.of("seven-habits")
                                ),
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "Which daily habit from that book is easiest to start this week?",
                                        "Daily Habits",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(24).plusMinutes(4),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                A very practical habit is to begin the day by naming the one important task that must move forward.

                                                It works because:
                                                - it reduces confusion
                                                - it protects attention
                                                - it trains your day around intention instead of reaction
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(24).plusMinutes(5),
                                        base.plusDays(24).plusMinutes(5),
                                        List.of("seven-habits")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("antidote"),
                new SessionSeedSpec(
                        "The Intelligent Investor and Emotion",
                        base.plusDays(25),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "What mindset shift from The Intelligent Investor helps with emotional investing?",
                                        "Mindset Shift",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(25).plusMinutes(1),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                A key shift is seeing the market as something you respond to with discipline, not something that should control your mood.

                                                The message is:
                                                - price movement is not wisdom
                                                - emotion is not strategy
                                                - patience and margin of safety matter more than excitement
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(25).plusMinutes(2),
                                        base.plusDays(25).plusMinutes(2),
                                        List.of()
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("antidote"),
                new SessionSeedSpec(
                        "Subtle Art and Emotional Support",
                        base.plusDays(26),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "I feel pulled by too many problems. Give me emotional support inspired by The Subtle Art of Not Giving a F*ck.",
                                        "Emotional Support",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(26).plusMinutes(1),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                You do not need to care about everything to be a good person. You only need to care about what is truly worth your energy.

                                                That means:
                                                - some problems are noise
                                                - some expectations are not yours to carry
                                                - your peace matters when choosing what deserves attention

                                                Emotional support becomes stronger when it gives you permission to release what is not meaningful.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(26).plusMinutes(2),
                                        base.plusDays(26).plusMinutes(2),
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "How can I do self reflection on what deserves my energy?",
                                        "Self-Reflection",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(26).plusMinutes(4),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                Ask yourself:

                                                - does this matter in the long run
                                                - is this connected to my values
                                                - am I reacting from ego or from meaning

                                                Self reflection helps you care with purpose instead of scattering your energy everywhere.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(26).plusMinutes(5),
                                        base.plusDays(26).plusMinutes(5),
                                        List.of()
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("antidote"),
                new SessionSeedSpec(
                        "Power of Habit and Bad Routines",
                        base.plusDays(27),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "Explain the habit loop from The Power of Habit in a very simple way.",
                                        "Concept Explanation",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(27).plusMinutes(1),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                The habit loop is:

                                                - cue
                                                - routine
                                                - reward

                                                A cue starts the pattern, the routine is the behavior, and the reward teaches your brain to remember it. If you want to change a habit, you usually work on the routine while understanding the cue and reward.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(27).plusMinutes(2),
                                        base.plusDays(27).plusMinutes(2),
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "Give me practical advice for replacing one bad routine with a better one.",
                                        "Practical Advice",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(27).plusMinutes(4),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                Keep the same cue if possible, then replace the routine with a healthier response.

                                                For example:
                                                - same cue: stress
                                                - old routine: mindless scrolling
                                                - new routine: five minutes of walking or writing

                                                Change sticks faster when the replacement is simple and available in the moment.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(27).plusMinutes(5),
                                        base.plusDays(27).plusMinutes(5),
                                        List.of()
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("antidote"),
                new SessionSeedSpec(
                        "Mastery and Slow Progress",
                        base.plusDays(28),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "How does MASTERY help when I feel slow and behind in my skill growth?",
                                        "Mindset Shift",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(28).plusMinutes(1),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                Mastery reframes slow progress as part of the process, not proof that you are failing.

                                                The shift is:
                                                - stop craving fast validation
                                                - respect apprenticeship
                                                - stay close to deliberate practice

                                                Long-term skill growth usually looks ordinary while it is happening.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(28).plusMinutes(2),
                                        base.plusDays(28).plusMinutes(2),
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "What daily habit would support mastery better than motivation?",
                                        "Daily Habits",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(28).plusMinutes(4),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                Build a daily habit around depth, not excitement.

                                                For example:
                                                - one focused practice block
                                                - one short review of mistakes
                                                - one note about what improved

                                                That habit trains continuity, which matters more than bursts of motivation.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(28).plusMinutes(5),
                                        base.plusDays(28).plusMinutes(5),
                                        List.of()
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("antidote"),
                new SessionSeedSpec(
                        "Restart Your Life with Emotional Healing",
                        base.plusDays(29),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "I feel stuck and self-sabotaging. Give me emotional support inspired by The Mountain Is You.",
                                        "Emotional Support",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(29).plusMinutes(1),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                Feeling stuck does not mean you are broken. Sometimes it means part of you is scared of change, loss, or uncertainty.

                                                Emotional healing often starts by saying:
                                                - this pattern is hurting me
                                                - I do not need to hate myself to change
                                                - I can rebuild slowly and honestly

                                                Support becomes useful when it lowers shame and opens a path forward.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(29).plusMinutes(2),
                                        base.plusDays(29).plusMinutes(2),
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "What self reflection question should I ask when I keep ruining my own progress?",
                                        "Self-Reflection",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(29).plusMinutes(4),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                Ask:

                                                - what am I trying to protect myself from
                                                - what belief makes growth feel unsafe
                                                - what old identity am I afraid to lose

                                                Self reflection on self-sabotage works best when it looks for fear beneath the behavior.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(29).plusMinutes(5),
                                        base.plusDays(29).plusMinutes(5),
                                        List.of()
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("antidote"),
                new SessionSeedSpec(
                        "Compound Effect and Future Results",
                        base.plusDays(30),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "How does The Compound Effect explain why small choices shape the next five years?",
                                        "Concept Explanation",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(30).plusMinutes(1),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                The main idea is that repeated small choices create large results because they stack quietly over time.

                                                The reason this matters is:
                                                - one choice feels small
                                                - repeated choices become direction
                                                - direction becomes a life pattern

                                                The future is often shaped less by one event and more by what you repeat.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(30).plusMinutes(2),
                                        base.plusDays(30).plusMinutes(2),
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "Give me a practical advice example of a small choice that changes a future result.",
                                        "Practical Advice",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(30).plusMinutes(4),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                A simple example is reading ten pages a day.

                                                The daily choice looks small, but over months it changes:
                                                - what you know
                                                - how you think
                                                - what opportunities you can use well

                                                Practical advice from this book is usually about respecting repetition more than intensity.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(30).plusMinutes(5),
                                        base.plusDays(30).plusMinutes(5),
                                        List.of()
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("antidote"),
                new SessionSeedSpec(
                        "Millionaire Mind and Wealth Beliefs",
                        base.plusDays(31),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "Help me do self reflection on my money beliefs after watching Secrets of the Millionaire Mind.",
                                        "Self-Reflection",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(31).plusMinutes(1),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                Start by noticing the beliefs you inherited or repeated without questioning them.

                                                Ask:
                                                - what did I learn to believe about money
                                                - do I see wealth as responsibility or danger
                                                - do I link success with guilt, fear, or freedom

                                                Self reflection on money beliefs matters because financial behavior often follows emotional programming.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(31).plusMinutes(2),
                                        base.plusDays(31).plusMinutes(2),
                                        List.of("millionaire-mind")
                                ),
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "What mindset shift would help me stop thinking like money is always running away?",
                                        "Mindset Shift",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(31).plusMinutes(4),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                Move from scarcity panic to stewardship.

                                                That means:
                                                - see money as something to manage wisely
                                                - stop treating every decision like an emergency
                                                - let consistency replace emotional swings

                                                A healthier money mindset is calmer, clearer, and more responsible.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(31).plusMinutes(5),
                                        base.plusDays(31).plusMinutes(5),
                                        List.of("millionaire-mind")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                viewer,
                bots.get("nabil_alawadi"),
                new SessionSeedSpec(
                        "Lessons from Yusuf Story",
                        base.plusDays(4),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "What moral lesson stands out from the story of Prophet Yusuf in the seeded content?",
                                        "Moral Lesson",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(4).plusMinutes(2),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                One of the strongest lessons is that hardship, betrayal, and delay do not cancel divine wisdom. The story teaches patience with trust, not patience with emptiness.

                                                It also highlights that character matters under pressure: restraint, sincerity, and reliance on Allah are part of the elevation, not just the ending of the story.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(4).plusMinutes(3),
                                        base.plusDays(4).plusMinutes(3),
                                        List.of("yusuf-story")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("matt_davella"),
                new SessionSeedSpec(
                        "Minimalism and Better Routines",
                        base.plusDays(5),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "How should I simplify my routine without making it feel fake or extreme?",
                                        "Routine Design",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(5).plusMinutes(2),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                Strip the routine down to what you can repeat when motivation is average, not when motivation is perfect.

                                                A good minimalist routine usually has:
                                                - one movement habit
                                                - one food or prep habit
                                                - one reflection or planning habit

                                                If the routine only works on your best day, it is not really simple yet.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(5).plusMinutes(3),
                                        base.plusDays(5).plusMinutes(3),
                                        List.of("mile-30-days", "self-help-gurus")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("hello_interview"),
                new SessionSeedSpec(
                        "Rate Limiting and Queue Choices",
                        base.plusDays(6),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "In an interview, how would you explain rate limiting for an AI chat API and when Kafka helps?",
                                        "System Design",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(6).plusMinutes(1),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                I would keep the answer concrete:

                                                ```java
                                                boolean allow(String userId) {
                                                    return tokenBucket.consume(userId, 1);
                                                }
                                                ```

                                                - rate limiting protects expensive model inference
                                                - queues help smooth bursts when work is async
                                                - Kafka becomes useful when you need durable event streams, retries, and downstream consumers like analytics or moderation

                                                For a synchronous chat request, I would still start with a direct request path and only introduce a queue where it solves a real bottleneck.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(6).plusMinutes(2),
                                        base.plusDays(6).plusMinutes(2),
                                        List.of("design-chatgpt", "kafka-60s")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                viewer,
                bots.get("yehia_radwan"),
                new SessionSeedSpec(
                        "Battery and Value Tradeoffs",
                        base.plusDays(7),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "If I care about battery and long-term value more than hype, how should I compare these phones?",
                                        "Buying Advice",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(7).plusMinutes(2),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                I would rank the decision filters like this:

                                                1. battery consistency in real use
                                                2. software stability and update confidence
                                                3. camera quality in the situations you actually use
                                                4. whether the launch price still makes sense against nearby competitors

                                                Raw specs create attention, but resale value and day-to-day reliability usually decide whether the purchase feels smart after two months.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(7).plusMinutes(3),
                                        base.plusDays(7).plusMinutes(3),
                                        List.of("huawei-return", "realme-review")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("dupamicaffeine"),
                new SessionSeedSpec(
                        "Restarting Habits After a Bad Week",
                        base.plusDays(8),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "How do I restart a habit after a week where I completely fell off?",
                                        "Daily Habits",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(8).plusMinutes(2),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                Restart by removing drama from the story. A bad week is data, not identity.

                                                Try this reset:
                                                - make the habit smaller for three days
                                                - attach it to a stable trigger you already do
                                                - measure only whether you returned, not whether it felt perfect

                                                Recovery speed matters more than streak length when you are building a durable habit.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(8).plusMinutes(3),
                                        base.plusDays(8).plusMinutes(3),
                                        List.of("big-impact", "quality-thoughts")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                viewer,
                bots.get("antidote"),
                new SessionSeedSpec(
                        "Choosing One Book Principle",
                        base.plusDays(9),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "If I only apply one idea from these book summaries this week, how do I choose the right one?",
                                        "Self-Reflection",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(9).plusMinutes(2),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                Choose the idea that removes the biggest friction in your current life, not the one that sounds the most impressive.

                                                A good filter is:
                                                - what problem keeps repeating?
                                                - which principle clearly addresses it?
                                                - what behavior would prove I applied it this week?

                                                The best lesson is the one that survives contact with real life.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(9).plusMinutes(3),
                                        base.plusDays(9).plusMinutes(3),
                                        List.of("millionaire-mind", "seven-habits")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("nabil_alawadi"),
                new SessionSeedSpec(
                        "Patience Without Passivity",
                        base.plusDays(10),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "How can patience be active instead of passive in the stories you seeded?",
                                        "Faith Guidance",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(10).plusMinutes(2),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                In these stories, patience is not surrendering effort. It is continuing to act with obedience, restraint, and trust while the outcome is still unseen.

                                                Active patience means:
                                                - guarding your character under pressure
                                                - refusing panic even when relief is delayed
                                                - continuing the right action while relying on Allah

                                                That is why prophetic patience feels strong, not passive.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(10).plusMinutes(3),
                                        base.plusDays(10).plusMinutes(3),
                                        List.of("yusuf-story", "shuaib-story")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                viewer,
                bots.get("matt_davella"),
                new SessionSeedSpec(
                        "Digital Declutter That Sticks",
                        base.plusDays(11),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "What is a realistic digital declutter plan that I can actually keep?",
                                        "Minimalism",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(11).plusMinutes(2),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                Make the environment a little quieter before you try to become more disciplined.

                                                Start with:
                                                - remove the highest-noise apps from your home screen
                                                - define one no-phone block during the day
                                                - keep only one capture system for notes and tasks

                                                Minimalism works best when it reduces decisions, not when it creates a new performance standard.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(11).plusMinutes(3),
                                        base.plusDays(11).plusMinutes(3),
                                        List.of("mile-30-days", "self-help-gurus")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("hello_interview"),
                new SessionSeedSpec(
                        "Queue Diagram for Support Chat",
                        base.plusDays(12),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "Give me a simple system plan with a mermaid diagram for a support chat app. I want to search later using system, diagram, queue, and cache.",
                                        "System Design",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(12).plusMinutes(1),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                Here is a compact system plan that is easy to explain in an interview:

                                                ```mermaid
                                                flowchart LR
                                                    U[User] --> API[API]
                                                    API --> APP[Chat Service]
                                                    APP --> CACHE[Cache]
                                                    APP --> Q[Queue]
                                                    Q --> WORKER[Worker]
                                                    WORKER --> DB[Database]
                                                ```

                                                Why this works:
                                                - the API keeps the request path simple
                                                - the cache protects hot reads
                                                - the queue absorbs spikes
                                                - the worker handles slower background tasks

                                                If you search this session later, the strongest words are system, diagram, queue, and cache.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(12).plusMinutes(2),
                                        base.plusDays(12).plusMinutes(2),
                                        List.of("design-chatgpt", "kafka-60s")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("hello_interview"),
                new SessionSeedSpec(
                        "Cache Search and Ranking Notes",
                        base.plusDays(13),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "I need a quick search plan for interview answers. Use easy words like search, ranking, cache, and scale.",
                                        "Preparation Strategy",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(13).plusMinutes(1),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                A clean search answer can be framed in four steps:

                                                1. define the search input and result ranking
                                                2. add a cache for repeated popular queries
                                                3. split write-heavy and read-heavy paths when scale grows
                                                4. measure latency, ranking quality, and failure cases

                                                Those four words search, ranking, cache, and scale are good anchors because they make the answer sound structured instead of random.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(13).plusMinutes(2),
                                        base.plusDays(13).plusMinutes(2),
                                        List.of("design-chatgpt")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("hello_interview"),
                new SessionSeedSpec(
                        "Behavioral Story for Design Round",
                        base.plusDays(14),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "Give me a simple behavioral story for a design round. I want to search by story, tradeoff, and teamwork.",
                                        "Behavioral Questions",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(14).plusMinutes(1),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                A simple behavioral story is:

                                                - the system was slow under load
                                                - the team had two options with a clear tradeoff
                                                - I proposed a smaller fix first, then a safer long-term design
                                                - I explained the tradeoff clearly and aligned the teamwork around the rollout

                                                If you want a searchable story, keep the words story, tradeoff, and teamwork in the answer because interview prep often depends on recall speed.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(14).plusMinutes(2),
                                        base.plusDays(14).plusMinutes(2),
                                        List.of("design-chatgpt")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("hello_interview"),
                new SessionSeedSpec(
                        "Simple Queue Example",
                        base.plusDays(15),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "Explain queue, retry, worker, and failure in a very simple way for interviews.",
                                        "Problem Solving",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(15).plusMinutes(1),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                Think of it like this:

                                                - the queue stores work when traffic jumps
                                                - the worker pulls one job at a time
                                                - retry handles temporary failure
                                                - after repeated failure, you move the job aside for inspection

                                                Those words queue, retry, worker, and failure are common interview words, so they are useful both for prep and for search.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(15).plusMinutes(2),
                                        base.plusDays(15).plusMinutes(2),
                                        List.of("kafka-60s")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("yehia_radwan"),
                new SessionSeedSpec(
                        "Price Battery Camera Check",
                        base.plusDays(16),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "I want a simple compare answer with common words like price, battery, camera, and value.",
                                        "Buying Advice",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(16).plusMinutes(1),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                For a simple compare, start with price, then check battery, then camera, then final value.

                                                - price tells you if the phone is even in the right range
                                                - battery tells you about daily comfort
                                                - camera tells you if the phone matches your style
                                                - value tells you whether the full package is worth the money

                                                If you search later, price, battery, camera, and value should find this fast.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(16).plusMinutes(2),
                                        base.plusDays(16).plusMinutes(2),
                                        List.of("huawei-return", "realme-review")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("dupamicaffeine"),
                new SessionSeedSpec(
                        "Small Habit Reset Plan",
                        base.plusDays(17),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "Give me a small habit plan with easy words like reset, habit, focus, and small.",
                                        "Daily Habits",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(17).plusMinutes(1),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                A small habit reset can be very simple:

                                                - reset the goal to one tiny action
                                                - keep the habit visible
                                                - protect your focus with one clear trigger
                                                - stay small until the action feels natural again

                                                The words reset, habit, focus, and small are strong search words because they match the heart of the plan.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(17).plusMinutes(2),
                                        base.plusDays(17).plusMinutes(2),
                                        List.of("big-impact", "quality-thoughts")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("antidote"),
                new SessionSeedSpec(
                        "Summary Action Plan",
                        base.plusDays(18),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "Make a very simple summary action plan. I want to search by summary, action, simple, and plan.",
                                        "Practical Advice",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(18).plusMinutes(1),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                Use this summary action plan:

                                                1. read the summary and pick one idea
                                                2. turn that idea into one visible action
                                                3. keep the action simple for one week
                                                4. review whether the plan actually changed behavior

                                                If you search later, summary, action, simple, and plan will bring this session back quickly.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(18).plusMinutes(2),
                                        base.plusDays(18).plusMinutes(2),
                                        List.of("millionaire-mind", "seven-habits")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("nabil_alawadi"),
                new SessionSeedSpec(
                        "Patience Story and Trust",
                        base.plusDays(19),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "Give me a simple answer I can search later with patience, story, trust, and heart.",
                                        "Reminder",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(19).plusMinutes(1),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                A simple spiritual reminder is this:

                                                - the story teaches patience when the path is long
                                                - trust keeps the heart steady when the result is delayed
                                                - patience is not silence only, it is patience with right action

                                                The words patience, story, trust, and heart are good search words because they hold the main lesson clearly.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(19).plusMinutes(2),
                                        base.plusDays(19).plusMinutes(2),
                                        List.of("yusuf-story", "shuaib-story")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("matt_davella"),
                new SessionSeedSpec(
                        "Simple Routine and Phone Focus",
                        base.plusDays(20),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "I want a routine plan with common words like routine, phone, focus, and simple.",
                                        "Routine Design",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        base.plusDays(20).plusMinutes(1),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                A simple routine plan could be:

                                                - start the morning without the phone for one block
                                                - give your focus to one meaningful task first
                                                - keep the routine simple enough that you can repeat it on busy days

                                                Routine, phone, focus, and simple are the best words to search because they match the full point of the advice.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        base.plusDays(20).plusMinutes(2),
                                        base.plusDays(20).plusMinutes(2),
                                        List.of("mile-30-days", "self-help-gurus")
                                )
                        )
                )
        );

        LocalDateTime recent = LocalDateTime.now().minusMinutes(30);

        seedSessionIfMissing(
                analyst,
                bots.get("hello_interview"),
                new SessionSeedSpec(
                        "Recent Analytics Input - Hello Interview",
                        recent,
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "I need a fresh system design answer about cache, queue, and latency for analytics input.",
                                        "System Design",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        recent.plusMinutes(1),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                A simple answer is:

                                                - cache improves repeated reads
                                                - queue absorbs burst traffic
                                                - latency should be measured at every main step

                                                These recent words cache, queue, and latency are good analytics input because they show a clear technical theme.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        recent.plusMinutes(2),
                                        recent.plusMinutes(2),
                                        List.of("design-chatgpt", "kafka-60s")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("yehia_radwan"),
                new SessionSeedSpec(
                        "Recent Analytics Input - Technology",
                        recent.plusMinutes(3),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "Give me a quick recent compare using price, battery, camera, and update.",
                                        "Buying Advice",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        recent.plusMinutes(4),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                For a quick recent compare:

                                                - price shows the real market position
                                                - battery shows daily comfort
                                                - camera shows content quality
                                                - update support shows long-term value

                                                These words price, battery, camera, and update are strong for analytics grouping.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        recent.plusMinutes(5),
                                        recent.plusMinutes(5),
                                        List.of("huawei-return", "realme-review")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("dupamicaffeine"),
                new SessionSeedSpec(
                        "Recent Analytics Input - Mindset",
                        recent.plusMinutes(6),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "I want a recent mindset answer with reset, focus, habit, and energy.",
                                        "Self-Reflection",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        recent.plusMinutes(7),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                A recent mindset reset can be very practical:

                                                - reset the story you tell yourself
                                                - protect focus with one clear step
                                                - keep the habit small
                                                - manage energy before expecting intensity

                                                Reset, focus, habit, and energy should make this easy to group in analytics.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        recent.plusMinutes(8),
                                        recent.plusMinutes(8),
                                        List.of("big-impact", "quality-thoughts")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("antidote"),
                new SessionSeedSpec(
                        "Recent Analytics Input - Book Actions",
                        recent.plusMinutes(9),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "Make a recent book summary answer with action, routine, plan, and progress.",
                                        "Practical Advice",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        recent.plusMinutes(10),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                A useful book action pattern is:

                                                - pick one action
                                                - fit it into a routine
                                                - keep the plan visible
                                                - review progress after a few days

                                                Action, routine, plan, and progress are simple words that should surface clearly in analytics.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        recent.plusMinutes(11),
                                        recent.plusMinutes(11),
                                        List.of("millionaire-mind", "seven-habits")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("nabil_alawadi"),
                new SessionSeedSpec(
                        "Recent Analytics Input - Patience",
                        recent.plusMinutes(12),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "Give me a recent reminder with patience, trust, prayer, and relief.",
                                        "Faith Guidance",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        recent.plusMinutes(13),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                A recent reminder can be framed simply:

                                                - patience keeps the heart steady
                                                - trust gives meaning to delay
                                                - prayer keeps connection alive
                                                - relief may come after a long wait

                                                Patience, trust, prayer, and relief are clean words for analytics themes.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        recent.plusMinutes(14),
                                        recent.plusMinutes(14),
                                        List.of("yusuf-story", "shuaib-story")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                analyst,
                bots.get("matt_davella"),
                new SessionSeedSpec(
                        "Recent Analytics Input - Lifestyle",
                        recent.plusMinutes(15),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "I need a recent lifestyle answer using routine, phone, sleep, and focus.",
                                        "Routine Design",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        recent.plusMinutes(16),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                A practical lifestyle answer is:

                                                - keep the routine simple
                                                - reduce phone noise before bed
                                                - protect sleep as a foundation
                                                - give your best focus to one important block

                                                Routine, phone, sleep, and focus should become a nice new analytics cluster.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        recent.plusMinutes(17),
                                        recent.plusMinutes(17),
                                        List.of("mile-30-days", "self-help-gurus")
                                )
                        )
                )
        );

        LocalDateTime viewerRecent = LocalDateTime.now().minusMinutes(18);

        seedSessionIfMissing(
                viewer,
                bots.get("antidote"),
                new SessionSeedSpec(
                        "Viewer Habit Basics",
                        viewerRecent,
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "What is the simplest lesson from Atomic Habits if I want to stay consistent?",
                                        "Concept Explanation",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        viewerRecent.plusMinutes(1),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                The simplest lesson is that consistency grows when the action is easy to repeat.

                                                Start small, repeat often, and let the repeated behavior shape your identity over time.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        viewerRecent.plusMinutes(2),
                                        viewerRecent.plusMinutes(2),
                                        List.of()
                                )
                        )
                )
        );

        seedSessionIfMissing(
                viewer,
                bots.get("antidote"),
                new SessionSeedSpec(
                        "Viewer Money Mindset",
                        viewerRecent.plusMinutes(3),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "What mindset shift from The Psychology of Money helps with stress around saving?",
                                        "Mindset Shift",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        viewerRecent.plusMinutes(4),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                A powerful shift is moving from panic to patience.

                                                Saving works better when you stop using emotion as your main guide and start using calm repetition instead.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        viewerRecent.plusMinutes(5),
                                        viewerRecent.plusMinutes(5),
                                        List.of()
                                )
                        )
                )
        );

        seedSessionIfMissing(
                viewer,
                bots.get("antidote"),
                new SessionSeedSpec(
                        "Viewer Human Nature Reflection",
                        viewerRecent.plusMinutes(6),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "How can I reflect on my own ego when a conflict keeps repeating?",
                                        "Self-Reflection",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        viewerRecent.plusMinutes(7),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                Ask what part of the conflict threatens your image, control, or expectation.

                                                Reflection becomes useful when it helps you see your own pattern, not only the other person's mistake.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        viewerRecent.plusMinutes(8),
                                        viewerRecent.plusMinutes(8),
                                        List.of()
                                )
                        )
                )
        );

        seedSessionIfMissing(
                viewer,
                bots.get("antidote"),
                new SessionSeedSpec(
                        "Viewer Daily Discipline",
                        viewerRecent.plusMinutes(9),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "Give me one daily habit from these books that helps with focus and discipline.",
                                        "Daily Habits",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        viewerRecent.plusMinutes(10),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                Start each day by naming one important action before distractions take over.

                                                That small habit trains focus, direction, and discipline at the same time.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        viewerRecent.plusMinutes(11),
                                        viewerRecent.plusMinutes(11),
                                        List.of("seven-habits")
                                )
                        )
                )
        );

        seedSessionIfMissing(
                viewer,
                bots.get("antidote"),
                new SessionSeedSpec(
                        "Viewer Gap - Parenting Tantrums",
                        viewerRecent.plusMinutes(12),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "How do I deal with my child's tantrums without yelling and without feeling guilty after?",
                                        "Practical Advice",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        viewerRecent.plusMinutes(13),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                The current book summaries help with mindset and behavior patterns, but they do not give a specific parenting framework.

                                                A careful next step would be to look for parenting-specific guidance on co-regulation, boundaries, and age-appropriate responses.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        viewerRecent.plusMinutes(14),
                                        viewerRecent.plusMinutes(14),
                                        List.of()
                                )
                        )
                )
        );

        seedSessionIfMissing(
                viewer,
                bots.get("antidote"),
                new SessionSeedSpec(
                        "Viewer Gap - Marriage Conflict",
                        viewerRecent.plusMinutes(15),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "How can I repair trust in my marriage after repeated arguments about money and silence?",
                                        "Emotional Support",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        viewerRecent.plusMinutes(16),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                The summaries touch mindset, money behavior, and communication principles, but they do not cover marriage repair in a specific, structured way.

                                                This is the kind of question that would benefit from dedicated relationship content rather than a general self-improvement summary.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        viewerRecent.plusMinutes(17),
                                        viewerRecent.plusMinutes(17),
                                        List.of()
                                )
                        )
                )
        );

        seedSessionIfMissing(
                viewer,
                bots.get("antidote"),
                new SessionSeedSpec(
                        "Viewer Gap - Career Switch Roadmap",
                        viewerRecent.plusMinutes(18),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "How do I switch careers into data analysis with a six month roadmap and project plan?",
                                        "Practical Advice",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        viewerRecent.plusMinutes(19),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                The ingested summaries support discipline and mastery, but they do not provide a specific career-switch roadmap for data analysis.

                                                This would likely appear as a content gap because it needs targeted career planning material.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        viewerRecent.plusMinutes(20),
                                        viewerRecent.plusMinutes(20),
                                        List.of()
                                )
                        )
                )
        );

        seedSessionIfMissing(
                viewer,
                bots.get("antidote"),
                new SessionSeedSpec(
                        "Viewer Gap - Grief and Loss",
                        viewerRecent.plusMinutes(21),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "How do I handle grief after losing someone close when I cannot focus on normal life anymore?",
                                        "Emotional Support",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        viewerRecent.plusMinutes(22),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                The current content helps with mindset and self-awareness, but grief support needs much more specific emotional and mental-health guidance.

                                                This question sits outside the strongest coverage of the current summaries and is a strong content-gap candidate.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        viewerRecent.plusMinutes(23),
                                        viewerRecent.plusMinutes(23),
                                        List.of()
                                )
                        )
                )
        );

        seedSessionIfMissing(
                viewer,
                bots.get("antidote"),
                new SessionSeedSpec(
                        "Viewer Gap - Social Anxiety at Work",
                        viewerRecent.plusMinutes(24),
                        List.of(
                                new MessageSeedSpec(
                                        MessageSender.USER,
                                        "How do I deal with social anxiety during work meetings and stop shaking when I speak?",
                                        "Emotional Support",
                                        MessageIntent.CONTENT_QUESTION,
                                        true,
                                        MessageStatus.CLASSIFIED,
                                        viewerRecent.plusMinutes(25),
                                        null,
                                        List.of()
                                ),
                                new MessageSeedSpec(
                                        MessageSender.BOT,
                                        """
                                                Some ideas from mindset books may help with self-talk, but this question needs more focused guidance around anxiety, meetings, and real coping tools.

                                                It is another strong content-gap signal because the current book set does not directly teach workplace social-anxiety support.
                                                """,
                                        null,
                                        null,
                                        null,
                                        MessageStatus.DELIVERED,
                                        viewerRecent.plusMinutes(26),
                                        viewerRecent.plusMinutes(26),
                                        List.of()
                                )
                        )
                )
        );
    }

    private void seedSessionIfMissing(User user, BotContext context, SessionSeedSpec spec) {
        ChatSession session = chatSessionRepo.findByChatbotId(context.chatbot().getId())
                .stream()
                .filter(existing -> existing.getUser().getId().equals(user.getId()))
                .filter(existing -> spec.sessionTopic().equals(existing.getSessionTopic()))
                .findFirst()
                .orElse(null);

        boolean needsMessages = session == null;
        if (session == null) {
            session = ChatSession.builder()
                    .chatbot(context.chatbot())
                    .user(user)
                    .status(ChatSessionStatus.ACTIVE)
                    .sessionTopic(spec.sessionTopic())
                    .build();
            session = chatSessionRepo.save(session);
            needsMessages = true;
        } else if (messageRepo.findBySessionIdOrderBySentAtAscIdAsc(session.getId()).isEmpty()) {
            needsMessages = true;
        }

        session.setStartedAt(spec.startedAt());
        session.setLastMessageAt(spec.messages().get(spec.messages().size() - 1).sentAt());
        session.setSessionTopic(spec.sessionTopic());
        session.setStatus(ChatSessionStatus.ACTIVE);
        chatSessionRepo.save(session);

        if (!needsMessages) {
            return;
        }

        for (MessageSeedSpec messageSpec : spec.messages()) {
            MessageClass messageClass = messageSpec.messageClassName() == null
                    ? null
                    : context.messageClasses().get(messageSpec.messageClassName());

            Message message = Message.builder()
                    .session(session)
                    .messageClass(messageClass)
                    .content(messageSpec.content())
                    .sender(messageSpec.sender())
                    .intent(messageSpec.intent())
                    .answeredWithSources(messageSpec.answeredWithSources())
                    .status(messageSpec.status())
                    .processedAt(messageSpec.processedAt())
                    .build();
            message = messageRepo.save(message);
            message.setSentAt(messageSpec.sentAt());
            message.setProcessedAt(messageSpec.processedAt());
            message = messageRepo.save(message);

            for (String alias : messageSpec.videoAliases()) {
                Video video = context.videos().get(alias);
                if (video == null) {
                    continue;
                }
                messageSourceRepo.save(MessageSource.builder()
                        .message(message)
                        .video(video)
                        .youtubeUrl("https://youtube.com/watch?v=" + video.getYoutubeVideoId())
                        .build());
            }
        }
    }

    private void seedAnalytics(BotContext context, List<AnalyticsSeedSpec> specs) {
        if (context == null) {
            return;
        }

        List<String> existingSummaries = analyticsReportRepo.findByChatbotId(context.chatbot().getId())
                .stream()
                .map(AnalyticsReport::getExecutiveSummary)
                .toList();

        for (AnalyticsSeedSpec spec : specs) {
            if (existingSummaries.contains(spec.executiveSummary())) {
                continue;
            }
            analyticsReportRepo.save(AnalyticsReport.builder()
                    .chatbot(context.chatbot())
                    .generatedAt(spec.generatedAt())
                    .contentGapCount(spec.contentGaps().size())
                    .classificationBreakdown(spec.classificationBreakdown())
                    .mostAskedClusters(spec.mostAskedClusters())
                    .executiveSummary(spec.executiveSummary())
                    .contentGaps(spec.contentGaps())
                    .mostCitedVideos(spec.mostCitedVideos())
                    .build());
        }
    }

    private List<ChannelSeedSpec> channelSpecs() {
        return List.of(
                new ChannelSeedSpec(
                        "dupamicaffeine",
                        "Dupamicaffeine",
                        "dupamicaffeine.seed@replime.local",
                        "Education",
                        "UCJlu6BjPWHZhzuCc0zVME0Q",
                        "@dupamicaffeine",
                        "https://www.youtube.com/@Dupamicaffeine",
                        "https://yt3.ggpht.com/mIkmvrpmY8W6RmHL83viMI5bnc02OFQ6Ik1VOI64BejkmHyVBtSaACC4lqB3Tl_9xQl0Vwmsug=s800-c-k-c0x00ffffff-no-rj",
                        8260000L,
                        Tone.ENCOURAGING,
                        Verbosity.BALANCED,
                        Formality.NEUTRAL,
                        "Education channel focused on mindset, self-reflection, and practical personal growth.",
                        "A self-development education channel about thought patterns, habits, clarity, and emotional awareness.",
                        "Ask me about mindset, self-reflection, habits, and practical personal growth.",
                        List.of("Concept Explanation", "Mindset Shift", "Practical Advice", "Emotional Support", "Self-Reflection", "Daily Habits"),
                        List.of(
                                new VideoSeedSpec("big-impact", "nm2GTagd8_o", "لحظة بسيطة، لكن أثرها كبير..", "01:02", 5, "https://i.ytimg.com/vi/nm2GTagd8_o/hqdefault.jpg", LocalDateTime.now().minusDays(1)),
                                new VideoSeedSpec("quality-thoughts", "ea0os7BegnI", "حياتك انعكاس لجودة افكارك", "01:05", 5, "https://i.ytimg.com/vi/ea0os7BegnI/hqdefault.jpg", LocalDateTime.now().minusDays(2))
                        )
                ),
                new ChannelSeedSpec(
                        "antidote",
                        "Antidote",
                        "antidote.seed@replime.local",
                        "Education",
                        "UCQUnqaW8Q33siyLYhisN7HQ",
                        "@antidote_thechannel",
                        "https://www.youtube.com/@Antidote_thechannel",
                        "https://yt3.ggpht.com/i7Kced5aMZOdkWaSa8uRL5LfFOXvq8s1QyAj72vLBIEbD_f1d56T7v8LkCiHWWzCrawfiUmonA=s800-c-k-c0x00ffffff-no-rj",
                        226000L,
                        Tone.NEUTRAL,
                        Verbosity.BALANCED,
                        Formality.NEUTRAL,
                        "Education channel using animated summaries and practical explanations of popular self-improvement books.",
                        "An educational channel focused on book summaries, behavior change, and applying ideas from personal growth literature.",
                        "Ask me about book lessons, personal growth ideas, and how to apply them in daily life.",
                        List.of("Concept Explanation", "Mindset Shift", "Practical Advice", "Self-Reflection", "Daily Habits", "Emotional Support"),
                        List.of(
                                new VideoSeedSpec("millionaire-mind", "Eua9Nrc7auY", "Secrets of the Millionaire Mind | Animated Book Summary", "20:14", 18, "https://i.ytimg.com/vi/Eua9Nrc7auY/hqdefault.jpg", LocalDateTime.now().minusDays(17)),
                                new VideoSeedSpec("seven-habits", "dw8XTxfNkNA", "The 7 Habits That Will Change Your Life | Animated Book Summary", "18:52", 16, "https://i.ytimg.com/vi/dw8XTxfNkNA/hqdefault.jpg", LocalDateTime.now().minusDays(52))
                        )
                ),
                new ChannelSeedSpec(
                        "hello_interview",
                        "Hello Interview",
                        "hellointerview.seed@replime.local",
                        "Software Engineering",
                        "UC3kf-QFT6FZzDk9JsPg8Svg",
                        "@hello_interview",
                        "https://www.youtube.com/@hello_interview",
                        "https://yt3.ggpht.com/EF0G_E_LsoqwayBpT8S4WheoMyMQHOhL6TMeM3sHZlew4Kmv7l7sTigvFv8MIudBSoOIbRyS=s800-c-k-c0x00ffffff-no-rj",
                        224000L,
                        Tone.NEUTRAL,
                        Verbosity.DETAILED,
                        Formality.NEUTRAL,
                        "Software engineering channel centered on coding interviews, system design, and technical preparation.",
                        "A software engineering channel about system design interviews, distributed systems concepts, algorithms, and interview preparation strategy.",
                        "Ask me about coding interviews, system design, algorithms, and interview preparation.",
                        List.of("Coding Interview", "System Design", "Algorithms", "Behavioral Questions", "Problem Solving", "Preparation Strategy"),
                        List.of(
                                new VideoSeedSpec("design-chatgpt", "KDLfKu1Pgag", "How to Design ChatGPT", "27:40", 24, "https://i.ytimg.com/vi/KDLfKu1Pgag/hqdefault.jpg", LocalDateTime.now().minusHours(4)),
                                new VideoSeedSpec("cap-theorem", "Ibf7wKf8MqU", "CAP theorem in system design interviews", "07:41", 8, "https://i.ytimg.com/vi/Ibf7wKf8MqU/hqdefault.jpg", LocalDateTime.now().minusDays(2)),
                                new VideoSeedSpec("kafka-60s", "AMMnSWYzaxs", "Kafka in 60s", "01:00", 3, "https://i.ytimg.com/vi/AMMnSWYzaxs/hqdefault.jpg", LocalDateTime.now().minusDays(7))
                        )
                ),
                new ChannelSeedSpec(
                        "yehia_radwan",
                        "Yehia Radwan يحيى رضوان",
                        "yehiaradwan.seed@replime.local",
                        "Technology",
                        "UCVJMlu9ObMGjDBkpTZkwpRg",
                        "@yehiaradwan",
                        "https://www.youtube.com/@YehiaRadwan",
                        "https://yt3.ggpht.com/NLAdL4a4OOpbROzxNfA9tpBIFlZHDuLD5Gg6exv0rqzMwd3cD81sunnE1BqtQHx86WsA7e4Rf4Y=s800-c-k-c0x00ffffff-no-rj",
                        2190000L,
                        Tone.FRIENDLY,
                        Verbosity.BALANCED,
                        Formality.NEUTRAL,
                        "Technology channel focused on phones, gadgets, tech market updates, and practical buying impressions.",
                        "A technology channel about smartphone news, product reviews, comparisons, and consumer-tech buying decisions.",
                        "Ask me about phone reviews, tech comparisons, recent launches, and buying advice.",
                        List.of("Tech News", "Product Review", "Tool Comparison", "How To", "Troubleshooting", "Buying Advice"),
                        List.of(
                                new VideoSeedSpec("huawei-return", "ol2nvEJ_0jw", "وأخيرا عودة هواوي للسوق المصري", "11:48", 12, "https://i.ytimg.com/vi/ol2nvEJ_0jw/hqdefault.jpg", LocalDateTime.now()),
                                new VideoSeedSpec("realme-review", "Btd_q0PR1q8", "Realme 16 Pro & Pro + || هل يستطيع المنافسة ؟؟", "14:06", 15, "https://i.ytimg.com/vi/Btd_q0PR1q8/hqdefault.jpg", LocalDateTime.now().minusDays(14))
                        )
                ),
                new ChannelSeedSpec(
                        "nabil_alawadi",
                        "الشيخ نبيل العوضي",
                        "nabilalawadi.seed@replime.local",
                        "Religion",
                        "UCpPZKwayH_pWPF20Ls0hgVw",
                        "@نبيل-العوضي",
                        "https://www.youtube.com/@%D9%86%D8%A8%D9%8A%D9%84-%D8%A7%D9%84%D8%B9%D9%88%D8%B6%D9%8A",
                        "https://yt3.ggpht.com/iR-ccQB9yhEvMX1WJuGS6cn0jlcdeiejvenhGJErOiyDCJqsDDLCYzcZ07_cl3RfRAxVkTXSHQ=s800-c-k-c0x00ffffff-no-rj",
                        2680000L,
                        Tone.NEUTRAL,
                        Verbosity.DETAILED,
                        Formality.FORMAL,
                        "Religion channel focused on prophetic stories, moral reminders, and spiritual reflection.",
                        "A religion channel covering prophetic stories, Islamic reminders, moral lessons, and faith-centered reflection.",
                        "اسأل عن القصص الإيمانية، الدروس الأخلاقية، والتأملات الروحية.",
                        List.of("Religious Story", "Faith Guidance", "Quran Reflection", "Moral Lesson", "Reminder", "Spiritual Advice"),
                        List.of(
                                new VideoSeedSpec("shuaib-story", "aJIpEzA6GQE", "نبيل العوضي | قصة سيدنا شعيب مع قوم مدين أصحاب الأيكة وكيف كان إنتقام الله منهم", "41:30", 28, "https://i.ytimg.com/vi/aJIpEzA6GQE/hqdefault.jpg", LocalDateTime.now()),
                                new VideoSeedSpec("yusuf-story", "q_4g6YLgnHA", "نبيل العوضي | قصة رؤيا يوسف عليه السلام و حسد إخوته و لماذا ألقوه في البئر و كيف أصبح عزيزًا لمصر", "38:45", 26, "https://i.ytimg.com/vi/q_4g6YLgnHA/hqdefault.jpg", LocalDateTime.now().minusDays(1))
                        )
                ),
                new ChannelSeedSpec(
                        "matt_davella",
                        "Matt D'Avella",
                        "mattdavella.seed@replime.local",
                        "Lifestyle",
                        "UCJ24N4O0bP7LGLBDvye7oCA",
                        "@mattdavella",
                        "https://www.youtube.com/@mattdavella",
                        "https://yt3.ggpht.com/Ldpkcur-En5Qn8rcowaWiU6xbNt_yMrs1mAVcSRBIOdq0tSyTmGGIALRcgfm1a8aGKgYiYDEIQ=s800-c-k-c0x00ffffff-no-rj",
                        4040000L,
                        Tone.NEUTRAL,
                        Verbosity.BALANCED,
                        Formality.CASUAL,
                        "Lifestyle channel about habits, minimalism, routines, and reflective self-improvement.",
                        "A lifestyle channel focused on routines, minimalism, self-improvement, and sustainable personal change.",
                        "Ask me about routines, minimalism, habits, and realistic self-improvement.",
                        List.of("Productivity", "Minimalism", "Habits", "Routine Design", "Self Improvement", "Personal Reflection"),
                        List.of(
                                new VideoSeedSpec("mile-30-days", "e3tXybpViHY", "I ran 1 mile every day for 30 days", "17:42", 15, "https://i.ytimg.com/vi/e3tXybpViHY/hqdefault.jpg", LocalDateTime.now().minusDays(23)),
                                new VideoSeedSpec("self-help-gurus", "9rH5eJCjhtg", "The problem with self-help gurus", "16:11", 14, "https://i.ytimg.com/vi/9rH5eJCjhtg/hqdefault.jpg", LocalDateTime.now().minusMonths(8))
                        )
                )
        );
    }

    private List<AnalyticsSeedSpec> helloInterviewReports() {
        LocalDateTime now = LocalDateTime.now();
        return List.of(
                new AnalyticsSeedSpec(
                        now.minusDays(6),
                        List.of(
                                new AnalyticsReport.ClassificationCount("System Design", 2, 50.0),
                                new AnalyticsReport.ClassificationCount("Problem Solving", 1, 25.0),
                                new AnalyticsReport.ClassificationCount("Preparation Strategy", 1, 25.0)
                        ),
                        List.of(
                                Map.of(
                                        "theme", "LLM and distributed system design",
                                        "count", 2,
                                        "exampleQuestions", List.of(
                                                "How would you design ChatGPT in a system design interview?",
                                                "Where does CAP theorem matter the most in that answer?"
                                        )
                                )
                        ),
                        List.of(
                                Map.of(
                                        "topic", "Caching tradeoffs in interview answers",
                                        "frequency", 1,
                                        "sampleQuestions", List.of("When would caching be the right simplification in a design interview?")
                                )
                        ),
                        "The audience is asking for interview-ready system design explanations with clear tradeoffs and modern examples. The strongest demand is around LLM-style architectures and how to explain distributed concepts crisply under interview pressure.",
                        List.of(
                                new AnalyticsReport.CitedVideo("KDLfKu1Pgag", "How to Design ChatGPT", 2),
                                new AnalyticsReport.CitedVideo("Ibf7wKf8MqU", "CAP theorem in system design interviews", 1)
                        )
                ),
                new AnalyticsSeedSpec(
                        now.minusDays(3),
                        List.of(
                                new AnalyticsReport.ClassificationCount("System Design", 3, 50.0),
                                new AnalyticsReport.ClassificationCount("Preparation Strategy", 2, 33.33),
                                new AnalyticsReport.ClassificationCount("Problem Solving", 1, 16.67)
                        ),
                        List.of(
                                Map.of(
                                        "theme", "Explaining tradeoffs under time pressure",
                                        "count", 3,
                                        "exampleQuestions", List.of(
                                                "How do I structure a design answer in 35 minutes?",
                                                "What tradeoffs should I say out loud instead of assuming?"
                                        )
                                )
                        ),
                        List.of(
                                Map.of(
                                        "topic", "Fallback plans when assumptions change mid-interview",
                                        "frequency", 2,
                                        "sampleQuestions", List.of("How do I recover if the interviewer changes the scale suddenly?")
                                )
                        ),
                        "Recent chats show a stronger focus on communication quality inside the interview, not only technical correctness. Users want templates for structuring tradeoffs, narrowing scope, and recovering gracefully when requirements shift.",
                        List.of(
                                new AnalyticsReport.CitedVideo("KDLfKu1Pgag", "How to Design ChatGPT", 3),
                                new AnalyticsReport.CitedVideo("AMMnSWYzaxs", "Kafka in 60s", 1)
                        )
                )
        );
    }

    private List<AnalyticsSeedSpec> dupamicaffeineReports() {
        LocalDateTime now = LocalDateTime.now();
        return List.of(
                new AnalyticsSeedSpec(
                        now.minusDays(5),
                        List.of(
                                new AnalyticsReport.ClassificationCount("Self-Reflection", 2, 50.0),
                                new AnalyticsReport.ClassificationCount("Daily Habits", 2, 50.0)
                        ),
                        List.of(
                                Map.of(
                                        "theme", "Interrupting negative thought loops",
                                        "count", 2,
                                        "exampleQuestions", List.of(
                                                "How can I interrupt negative thought loops in a practical way?",
                                                "What daily habit would make that easier?"
                                        )
                                )
                        ),
                        List.of(
                                Map.of(
                                        "topic", "Long-term consistency during hard weeks",
                                        "frequency", 1,
                                        "sampleQuestions", List.of("How do I keep going when the habit stops feeling motivating?")
                                )
                        ),
                        "The questions cluster around emotional clarity, thought quality, and small repeatable habits. The audience responds well to practical frameworks, and the biggest growth opportunity is content about consistency when motivation drops.",
                        List.of(
                                new AnalyticsReport.CitedVideo("ea0os7BegnI", "حياتك انعكاس لجودة افكارك", 2),
                                new AnalyticsReport.CitedVideo("nm2GTagd8_o", "لحظة بسيطة، لكن أثرها كبير..", 1)
                        )
                ),
                new AnalyticsSeedSpec(
                        now.minusDays(2),
                        List.of(
                                new AnalyticsReport.ClassificationCount("Daily Habits", 3, 42.86),
                                new AnalyticsReport.ClassificationCount("Self-Reflection", 2, 28.57),
                                new AnalyticsReport.ClassificationCount("Practical Advice", 2, 28.57)
                        ),
                        List.of(
                                Map.of(
                                        "theme", "Restarting after inconsistency",
                                        "count", 3,
                                        "exampleQuestions", List.of(
                                                "How do I restart a habit after a bad week?",
                                                "How do I stop one failure from ruining the whole plan?"
                                        )
                                )
                        ),
                        List.of(
                                Map.of(
                                        "topic", "Handling guilt after missing routines",
                                        "frequency", 2,
                                        "sampleQuestions", List.of("How do I reset without feeling like I failed again?")
                                )
                        ),
                        "The newer sessions lean toward recovery, self-compassion, and practical resets. Users are not only asking how to build a habit, they are asking how to come back after slipping without turning it into a personal verdict.",
                        List.of(
                                new AnalyticsReport.CitedVideo("ea0os7BegnI", "Quality of Thoughts", 3),
                                new AnalyticsReport.CitedVideo("nm2GTagd8_o", "Small Moment Big Impact", 2)
                        )
                )
        );
    }

    private List<AnalyticsSeedSpec> yehiaReports() {
        LocalDateTime now = LocalDateTime.now();
        return List.of(
                new AnalyticsSeedSpec(
                        now.minusDays(4),
                        List.of(
                                new AnalyticsReport.ClassificationCount("Product Review", 2, 66.67),
                                new AnalyticsReport.ClassificationCount("Buying Advice", 1, 33.33)
                        ),
                        List.of(
                                Map.of(
                                        "theme", "Phone buying decisions",
                                        "count", 2,
                                        "exampleQuestions", List.of(
                                                "I want a quick comparison between the recent Huawei return and the Realme phone mention. What should I focus on?",
                                                "What matters more: raw specs or overall value?"
                                        )
                                )
                        ),
                        List.of(
                                Map.of(
                                        "topic", "Long-term update support",
                                        "frequency", 1,
                                        "sampleQuestions", List.of("Should software support change the buying decision more than launch hype?")
                                )
                        ),
                        "Viewers are leaning toward practical phone decisions rather than pure launch excitement. The strongest interest is in price-to-value comparisons and how to weigh brand momentum against real day-to-day usefulness.",
                        List.of(
                                new AnalyticsReport.CitedVideo("ol2nvEJ_0jw", "وأخيرا عودة هواوي للسوق المصري", 1),
                                new AnalyticsReport.CitedVideo("Btd_q0PR1q8", "Realme 16 Pro & Pro + || هل يستطيع المنافسة ؟؟", 1)
                        )
                ),
                new AnalyticsSeedSpec(
                        now.minusDays(1),
                        List.of(
                                new AnalyticsReport.ClassificationCount("Buying Advice", 3, 42.86),
                                new AnalyticsReport.ClassificationCount("Product Review", 2, 28.57),
                                new AnalyticsReport.ClassificationCount("Troubleshooting", 2, 28.57)
                        ),
                        List.of(
                                Map.of(
                                        "theme", "Battery life versus overall value",
                                        "count", 3,
                                        "exampleQuestions", List.of(
                                                "If I care more about battery than launch hype, what should I compare first?",
                                                "What matters more, brand confidence or long-term reliability?"
                                        )
                                )
                        ),
                        List.of(
                                Map.of(
                                        "topic", "After-sale software support",
                                        "frequency", 2,
                                        "sampleQuestions", List.of("Should update policy matter more than headline specs?")
                                )
                        ),
                        "Recent questions are less about flashy announcements and more about ownership experience. People want practical buying confidence: battery behavior, update support, resale logic, and whether launch pricing is still justified.",
                        List.of(
                                new AnalyticsReport.CitedVideo("Btd_q0PR1q8", "Realme 16 Pro review", 3),
                                new AnalyticsReport.CitedVideo("ol2nvEJ_0jw", "Huawei return to Egypt", 2)
                        )
                )
        );
    }

    private List<AnalyticsSeedSpec> antidoteReports() {
        LocalDateTime now = LocalDateTime.now();
        return List.of(
                new AnalyticsSeedSpec(
                        now.minusDays(5),
                        List.of(
                                new AnalyticsReport.ClassificationCount("Practical Advice", 3, 50.0),
                                new AnalyticsReport.ClassificationCount("Self-Reflection", 2, 33.33),
                                new AnalyticsReport.ClassificationCount("Daily Habits", 1, 16.67)
                        ),
                        List.of(
                                Map.of(
                                        "theme", "Turning summaries into action",
                                        "count", 3,
                                        "exampleQuestions", List.of(
                                                "How do I apply a book summary instead of just enjoying it?",
                                                "How do I choose one principle to practice this week?"
                                        )
                                )
                        ),
                        List.of(
                                Map.of(
                                        "topic", "Tracking one small weekly behavior",
                                        "frequency", 2,
                                        "sampleQuestions", List.of("What is the smallest behavior that proves I applied the idea?")
                                )
                        ),
                        "The strongest pattern is action anxiety: viewers like the summaries but want help choosing one behavior that is simple enough to keep. The best follow-up content would bridge inspiration and execution more directly.",
                        List.of(
                                new AnalyticsReport.CitedVideo("Eua9Nrc7auY", "Secrets of the Millionaire Mind", 2),
                                new AnalyticsReport.CitedVideo("dw8XTxfNkNA", "The 7 Habits That Will Change Your Life", 2)
                        )
                ),
                new AnalyticsSeedSpec(
                        now.minusDays(1),
                        List.of(
                                new AnalyticsReport.ClassificationCount("Self-Reflection", 3, 42.86),
                                new AnalyticsReport.ClassificationCount("Practical Advice", 2, 28.57),
                                new AnalyticsReport.ClassificationCount("Mindset Shift", 2, 28.57)
                        ),
                        List.of(
                                Map.of(
                                        "theme", "Choosing the right lesson for the current season",
                                        "count", 3,
                                        "exampleQuestions", List.of(
                                                "Which lesson should I pick first if several sound useful?",
                                                "How do I know which principle fits my actual problem?"
                                        )
                                )
                        ),
                        List.of(
                                Map.of(
                                        "topic", "Avoiding overload from too many good ideas",
                                        "frequency", 1,
                                        "sampleQuestions", List.of("How do I stop collecting ideas and start practicing one?")
                                )
                        ),
                        "The newer conversations suggest that curation is now as important as explanation. Users want help identifying the one principle that best matches their immediate struggle instead of adding another list of good intentions.",
                        List.of(
                                new AnalyticsReport.CitedVideo("dw8XTxfNkNA", "The 7 Habits That Will Change Your Life", 3),
                                new AnalyticsReport.CitedVideo("Eua9Nrc7auY", "Secrets of the Millionaire Mind", 1)
                        )
                )
        );
    }

    private List<AnalyticsSeedSpec> nabilReports() {
        LocalDateTime now = LocalDateTime.now();
        return List.of(
                new AnalyticsSeedSpec(
                        now.minusDays(4),
                        List.of(
                                new AnalyticsReport.ClassificationCount("Moral Lesson", 2, 40.0),
                                new AnalyticsReport.ClassificationCount("Faith Guidance", 2, 40.0),
                                new AnalyticsReport.ClassificationCount("Reminder", 1, 20.0)
                        ),
                        List.of(
                                Map.of(
                                        "theme", "Patience and trust in prophetic stories",
                                        "count", 2,
                                        "exampleQuestions", List.of(
                                                "What moral lesson stands out from the story of Prophet Yusuf?",
                                                "How can patience be active instead of passive?"
                                        )
                                )
                        ),
                        List.of(
                                Map.of(
                                        "topic", "Applying story-based lessons during personal hardship",
                                        "frequency", 1,
                                        "sampleQuestions", List.of("How do I translate these stories into behavior when life feels delayed?")
                                )
                        ),
                        "The main attraction is not only the story details, but the emotional meaning people draw from them. Viewers are looking for guidance on patience, character under pressure, and how trust in Allah shapes action during uncertainty.",
                        List.of(
                                new AnalyticsReport.CitedVideo("q_4g6YLgnHA", "Story of Prophet Yusuf", 2),
                                new AnalyticsReport.CitedVideo("aJIpEzA6GQE", "Story of Prophet Shuaib", 1)
                        )
                ),
                new AnalyticsSeedSpec(
                        now.minusHours(18),
                        List.of(
                                new AnalyticsReport.ClassificationCount("Faith Guidance", 3, 50.0),
                                new AnalyticsReport.ClassificationCount("Spiritual Advice", 2, 33.33),
                                new AnalyticsReport.ClassificationCount("Quran Reflection", 1, 16.67)
                        ),
                        List.of(
                                Map.of(
                                        "theme", "Strength during delayed outcomes",
                                        "count", 3,
                                        "exampleQuestions", List.of(
                                                "How do I stay steady when relief is delayed?",
                                                "What does active trust actually look like?"
                                        )
                                )
                        ),
                        List.of(
                                Map.of(
                                        "topic", "Balancing emotion with obedience",
                                        "frequency", 1,
                                        "sampleQuestions", List.of("How do I respond spiritually without becoming passive?")
                                )
                        ),
                        "Recent spiritual questions center on endurance with direction. People want language that helps them act, restrain themselves, and keep perspective while waiting for clarity rather than treating patience as simple inactivity.",
                        List.of(
                                new AnalyticsReport.CitedVideo("q_4g6YLgnHA", "Story of Prophet Yusuf", 3),
                                new AnalyticsReport.CitedVideo("aJIpEzA6GQE", "Story of Prophet Shuaib", 2)
                        )
                )
        );
    }

    private List<AnalyticsSeedSpec> mattReports() {
        LocalDateTime now = LocalDateTime.now();
        return List.of(
                new AnalyticsSeedSpec(
                        now.minusDays(3),
                        List.of(
                                new AnalyticsReport.ClassificationCount("Routine Design", 2, 33.33),
                                new AnalyticsReport.ClassificationCount("Minimalism", 2, 33.33),
                                new AnalyticsReport.ClassificationCount("Self Improvement", 2, 33.33)
                        ),
                        List.of(
                                Map.of(
                                        "theme", "Simple routines that survive average days",
                                        "count", 2,
                                        "exampleQuestions", List.of(
                                                "How should I simplify my routine without becoming extreme?",
                                                "What makes a minimalist routine sustainable?"
                                        )
                                )
                        ),
                        List.of(
                                Map.of(
                                        "topic", "Keeping self-improvement realistic",
                                        "frequency", 1,
                                        "sampleQuestions", List.of("How do I improve without turning it into another performance project?")
                                )
                        ),
                        "The audience is drawn to lower-friction self-improvement. They want routines that stay honest on ordinary days and guidance that reduces noise without becoming another rigid identity project.",
                        List.of(
                                new AnalyticsReport.CitedVideo("e3tXybpViHY", "I ran 1 mile every day for 30 days", 2),
                                new AnalyticsReport.CitedVideo("9rH5eJCjhtg", "The problem with self-help gurus", 1)
                        )
                ),
                new AnalyticsSeedSpec(
                        now.minusHours(12),
                        List.of(
                                new AnalyticsReport.ClassificationCount("Minimalism", 3, 42.86),
                                new AnalyticsReport.ClassificationCount("Productivity", 2, 28.57),
                                new AnalyticsReport.ClassificationCount("Personal Reflection", 2, 28.57)
                        ),
                        List.of(
                                Map.of(
                                        "theme", "Digital declutter and decision reduction",
                                        "count", 3,
                                        "exampleQuestions", List.of(
                                                "What is a realistic digital declutter plan?",
                                                "How do I make my environment quieter without going extreme?"
                                        )
                                )
                        ),
                        List.of(
                                Map.of(
                                        "topic", "Choosing one system for notes and tasks",
                                        "frequency", 2,
                                        "sampleQuestions", List.of("How many tools should I keep before productivity becomes clutter?")
                                )
                        ),
                        "The latest sessions point toward digital simplification more than physical decluttering. Users want fewer inputs, clearer defaults, and systems that reduce choices instead of rewarding constant optimization.",
                        List.of(
                                new AnalyticsReport.CitedVideo("9rH5eJCjhtg", "The problem with self-help gurus", 2),
                                new AnalyticsReport.CitedVideo("e3tXybpViHY", "I ran 1 mile every day for 30 days", 2)
                        )
                )
        );
    }

    private String classKey(String categoryName, String className) {
        return categoryName + "::" + className;
    }

    private record BotContext(
            Chatbot chatbot,
            Map<String, MessageClass> messageClasses,
            Map<String, Video> videos
    ) {
    }

    private record ChannelSeedSpec(
            String key,
            String chatbotName,
            String ownerEmail,
            String categoryName,
            String channelId,
            String handle,
            String channelUrl,
            String avatarUrl,
            long subscriberCount,
            Tone tone,
            Verbosity verbosity,
            Formality formality,
            String description,
            String aiDescription,
            String greeting,
            List<String> messageClasses,
            List<VideoSeedSpec> videos
    ) {
        String ownerName() {
            return chatbotName;
        }
    }

    private record VideoSeedSpec(
            String alias,
            String youtubeVideoId,
            String title,
            String duration,
            int totalChunks,
            String thumbnailUrl,
            LocalDateTime processedAt
    ) {
    }

    private record SessionSeedSpec(
            String sessionTopic,
            LocalDateTime startedAt,
            List<MessageSeedSpec> messages
    ) {
    }

    private record MessageSeedSpec(
            MessageSender sender,
            String content,
            String messageClassName,
            MessageIntent intent,
            Boolean answeredWithSources,
            MessageStatus status,
            LocalDateTime sentAt,
            LocalDateTime processedAt,
            List<String> videoAliases
    ) {
    }

    private record AnalyticsSeedSpec(
            LocalDateTime generatedAt,
            List<AnalyticsReport.ClassificationCount> classificationBreakdown,
            List<Map<String, Object>> mostAskedClusters,
            List<Map<String, Object>> contentGaps,
            String executiveSummary,
            List<AnalyticsReport.CitedVideo> mostCitedVideos
    ) {
    }
}
