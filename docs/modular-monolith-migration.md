# Modular monolith migration plan

This project is currently organized around technical layers such as `controllers`, `services`, `entities`, and `configs`. To convert it into a modular monolith, each business capability should become a package boundary under `com.example.demo`.

## Target module layout

- `identity` - authentication, signup, JWT/OAuth2, users, roles, security configuration.
- `verification` - influencer verification requests, approvals, confirmations.
- `chatbot` - chatbot definitions, config, categories, message classes.
- `content` - training sources, videos, YouTube sync, indexing, retry jobs.
- `conversation` - chat sessions, messages, source tracking, AI interaction.
- `analytics` - reports, content gaps, message analysis.
- `shared` - cross-cutting infrastructure such as security, RabbitMQ, WebSocket, database configuration, exception handling.

## Recommended package map

| Business area | Existing classes to move | Target package |
| --- | --- | --- |
| Identity | `AuthService`, `UserService`, `CustomOidcUserService`, `JwtService`, `AuthController`, `UserController`, `User` | `com.example.demo.identity.*` |
| Verification | `InfluencerVerificationService`, `InfluencerVerification`, `InfluencerVerificationController`, `InfluencerVerificationRepo` | `com.example.demo.verification.*` |
| Chatbot | `ChatbotService`, `ChatbotConfigService`, `ChatbotCategoryService`, `MessageClassService`, `Chatbot`, `ChatbotConfig`, `ChatbotCategory`, `MessageClass` | `com.example.demo.chatbot.*` |
| Content | `TrainingSourceService`, `VideoService`, `YoutubeClientService`, `TrainingSource`, `Video`, `VideoIndexPublisher`, `VideoRetryScheduler` | `com.example.demo.content.*` |
| Conversation | `ChatSessionService`, `MessageService`, `ChatSession`, `Message`, `MessageSource`, `ChatSessionController` | `com.example.demo.conversation.*` |
| Analytics | `AnalyticsService`, `AnalyticsReport`, `AnalyticsController`, `AnalyticsReportRepo` | `com.example.demo.analytics.*` |
| Shared | `SecurityConfiguration`, `JwtAuthFilter`, `GlobalExceptionHandler`, `RabbitMQConfig`, `WebSocketConfig`, `WebClientConfig`, `RequestTracingFilter` | `com.example.demo.shared.*` |

## Migration steps

1. Create package roots for each module.
2. Move only the code that belongs to one business capability.
3. Keep the same package names across the app while updating imports gradually.
4. Split `controllers` into `api`, `services` into `application`, `entities` into `domain`, and persistence/security code into `infrastructure`.
5. Keep shared concerns in one cross-module package to avoid circular dependencies.
6. Add import restrictions only after the module structure is stable.

## Current migration status

The identity, verification, and analytics slices now have explicit `api`,
`application`, `domain`, and `infrastructure` packages. Their migrated
controllers and services are the runtime entry points. The former layer-based
types remain as source-compatibility adapters while the remaining chatbot,
content, and conversation classes are moved.

During this transition, legacy analytics and verification repository contracts
remain in `com.example.demo.repos`, while new module code uses the repositories
under its module `infrastructure` package. This prevents an incomplete move
from forcing unrelated legacy services to change in the same step.

## Dependency direction

The ideal rule is:

- `api` -> `application` -> `domain`
- `infrastructure` depends on `domain` and may support `application`
- `shared` depends on nothing business-specific and can be used by all modules

This keeps the modules loosely coupled and prevents the `controllers` and `services` packages from becoming a giant dependency hub.
