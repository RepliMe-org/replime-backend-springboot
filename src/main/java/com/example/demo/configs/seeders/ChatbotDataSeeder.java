package com.example.demo.configs.seeders;

import com.example.demo.entities.ChatbotCategory;
import com.example.demo.entities.MessageClass;
import com.example.demo.entities.utils.MessageClassType;
import com.example.demo.repos.ChatbotCategoryRepo;
import com.example.demo.repos.MessageClassRepo;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@Order(1) // ensures this seeder runs first, if there are order dependencies
public class ChatbotDataSeeder implements Seeder {

    private final ChatbotCategoryRepo categoryRepo;
    private final MessageClassRepo messageClassRepo;

    public ChatbotDataSeeder(ChatbotCategoryRepo categoryRepo, MessageClassRepo messageClassRepo) {
        this.categoryRepo = categoryRepo;
        this.messageClassRepo = messageClassRepo;
    }

    @Override
    public void seed() {
        Map<String, List<String>> taxonomy = new LinkedHashMap<>();
        taxonomy.put("Education", List.of(
                "Concept Explanation",
                "Mindset Shift",
                "Practical Advice",
                "Emotional Support",
                "Self-Reflection",
                "Daily Habits"
        ));
        taxonomy.put("Software Engineering", List.of(
                "Coding Interview",
                "System Design",
                "Algorithms",
                "Behavioral Questions",
                "Problem Solving",
                "Preparation Strategy"
        ));
        taxonomy.put("Technology", List.of(
                "Tech News",
                "Product Review",
                "Tool Comparison",
                "How To",
                "Troubleshooting",
                "Buying Advice"
        ));
        taxonomy.put("Religion", List.of(
                "Religious Story",
                "Faith Guidance",
                "Quran Reflection",
                "Moral Lesson",
                "Reminder",
                "Spiritual Advice"
        ));
        taxonomy.put("Lifestyle", List.of(
                "Productivity",
                "Minimalism",
                "Habits",
                "Routine Design",
                "Self Improvement",
                "Personal Reflection"
        ));

        Map<String, ChatbotCategory> categoriesByName = categoryRepo.findAll()
                .stream()
                .collect(java.util.stream.Collectors.toMap(
                        ChatbotCategory::getName,
                        category -> category,
                        (existing, duplicate) -> existing
                ));

        for (String categoryName : taxonomy.keySet()) {
            ChatbotCategory category = categoriesByName.get(categoryName);
            if (category == null) {
                category = categoryRepo.save(ChatbotCategory.builder()
                        .name(categoryName)
                        .isDeleted(false)
                        .build());
                categoriesByName.put(categoryName, category);
            } else if (category.isDeleted()) {
                category.setDeleted(false);
                categoryRepo.save(category);
            }
        }

        for (Map.Entry<String, List<String>> entry : taxonomy.entrySet()) {
            ChatbotCategory category = categoriesByName.get(entry.getKey());
            for (String className : entry.getValue()) {
                if (!messageClassRepo.existsByCategoryIdAndName(category.getId(), className)) {
                    messageClassRepo.save(MessageClass.builder()
                            .name(className)
                            .category(category)
                            .type(MessageClassType.SYSTEM)
                            .isActive(true)
                            .build());
                }
            }
        }

        System.out.println("Ensured final showcase taxonomy categories and message classes are seeded.");
    }
}

