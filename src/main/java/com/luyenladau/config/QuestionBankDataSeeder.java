package com.luyenladau.config;

import com.luyenladau.domain.questionbank.entity.QuestionBank;
import com.luyenladau.domain.questionbank.repository.QuestionBankRepository;
import com.luyenladau.domain.questionbank.entity.QuestionBankSeedState;
import com.luyenladau.domain.questionbank.repository.QuestionBankSeedStateRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Initializes sample questions once and preserves later admin edits/deletions.
 */
@Slf4j
@Component
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "app.seed-content", havingValue = "true", matchIfMissing = true)
@Order(3)
@RequiredArgsConstructor
public class QuestionBankDataSeeder implements CommandLineRunner {
    public record SeedQuestion(String category, String level, String question, String answer, List<String> skills) {}

    public static List<QuestionBank> loadQuestions() {
        try (var input = new org.springframework.core.io.ClassPathResource("data/question-bank.vi.json").getInputStream()) {
            var items = new com.fasterxml.jackson.databind.ObjectMapper().readValue(input,
                    new com.fasterxml.jackson.core.type.TypeReference<List<SeedQuestion>>() {});
            return items.stream().map(item -> QuestionBank.builder().category(item.category()).level(item.level())
                    .domain("Công nghệ thông tin").targetRoles(List.of("Kỹ sư phần mềm"))
                    .question(item.question()).answer(item.answer()).skills(item.skills())
                    .fingerprint(fingerprint(item.question())).build()).toList();
        } catch (java.io.IOException error) {
            throw new IllegalStateException("Cannot load Vietnamese question bank", error);
        }
    }

    private static String fingerprint(String question) {
        try {
            var normalized = question.strip().replaceAll("\\s+", " ").toLowerCase(java.util.Locale.ROOT);
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                    .digest(normalized.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    private final QuestionBankRepository questionBankRepository;
    private final QuestionBankSeedStateRepository seedStateRepository;
    private static final String SEED_ID = "default-question-bank";

    @Override
    @Transactional
    public void run(String... args) {
        if (seedStateRepository.existsById(SEED_ID)) return;
        if (questionBankRepository.count() > 0) {
            seedStateRepository.save(new QuestionBankSeedState(SEED_ID));
            log.info("Question bank already seeded — skipping.");
            return;
        }

        log.info("Seeding question bank with sample data...");

        List<QuestionBank> questions = loadQuestions();

        questionBankRepository.saveAll(questions);
        seedStateRepository.save(new QuestionBankSeedState(SEED_ID));
        log.info("Seeded {} question bank entries.", questions.size());
    }
}
