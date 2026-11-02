package com.luyenladau.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.luyenladau.common.enums.Difficulty;
import com.luyenladau.domain.codeexecution.entity.Problem;
import com.luyenladau.domain.codeexecution.entity.TestCase;
import com.luyenladau.domain.codeexecution.repository.ProblemRepository;
import com.luyenladau.domain.codeexecution.entity.ProblemSeedState;
import com.luyenladau.domain.codeexecution.repository.ProblemSeedStateRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;
import java.util.List;
import java.util.Map;

/**
 * Initializes an empty database once from db/seed/problems.json.
 * Existing installations and later admin edits/deletions are preserved.
 */
@Component
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "app.seed-content", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
public class ProblemDataSeeder implements CommandLineRunner {

    private final ProblemRepository problemRepository;
    private final ObjectMapper objectMapper;
    private final ProblemSeedStateRepository seedStateRepository;
    private static final String SEED_ID = "default-coding-problems";

    @Override
    @Transactional
    public void run(String... args) throws Exception {
        if (seedStateRepository.existsById(SEED_ID)) return;
        // Adopt existing installations without restoring deleted defaults or overwriting edits.
        if (problemRepository.count() > 0) {
            repairLegacyTwoSumTest();
            seedStateRepository.save(new ProblemSeedState(SEED_ID));
            return;
        }
        ClassPathResource resource = new ClassPathResource("db/seed/problems.json");
        if (!resource.exists()) {
            log.warn("Seed file db/seed/problems.json not found — skipping seeding.");
            return;
        }

        try (InputStream is = resource.getInputStream()) {
            List<Map<String, Object>> problems = objectMapper.readValue(is,
                    objectMapper.getTypeFactory().constructCollectionType(List.class, Map.class));

            int created = 0;
            for (Map<String, Object> pMap : problems) {
                Problem problem = Problem.builder()
                        .code((String) pMap.get("code"))
                        .title((String) pMap.get("title"))
                        .difficulty(Difficulty.valueOf(((String) pMap.get("difficulty")).toUpperCase()))
                        .category((String) pMap.get("category"))
                        .description((String) pMap.get("description"))
                        .examples(objectMapper.writeValueAsString(pMap.get("examples")))
                        .constraints(objectMapper.writeValueAsString(pMap.get("constraints")))
                        .timeLimitSeconds((Integer) pMap.getOrDefault("timeLimitSeconds", 10))
                        .boilerplateCode(objectMapper.writeValueAsString(pMap.get("languages")))
                        .acceptedRate((String) pMap.get("acceptedRate"))
                        .timeLimitDisplay((String) pMap.get("timeLimitDisplay"))
                        .build();

                @SuppressWarnings("unchecked")
                List<Map<String, Object>> testCases = (List<Map<String, Object>>) pMap.get("testCases");
                if (testCases != null) {
                    for (Map<String, Object> tcMap : testCases) {
                        TestCase tc = TestCase.builder()
                                .problem(problem)
                                .input((String) tcMap.get("input"))
                                .expectedOutput((String) tcMap.get("expectedOutput"))
                                .isHidden(Boolean.TRUE.equals(tcMap.get("isHidden")))
                                .orderIndex((Integer) tcMap.getOrDefault("orderIndex", 0))
                                .build();
                        problem.getTestCases().add(tc);
                    }
                }

                problemRepository.save(problem);
                created++;
                log.info("Seeded problem: {} — {}", problem.getCode(), problem.getTitle());
            }

            seedStateRepository.save(new ProblemSeedState(SEED_ID));
            log.info("Seeded {} coding problems on first initialization.", created);
        }
    }

    /** Correct only the known invalid seed answer; leave all other admin data intact. */
    private void repairLegacyTwoSumTest() {
        problemRepository.findByCode("#001").ifPresent(problem -> {
            boolean repaired = false;
            for (TestCase test : problem.getTestCases()) {
                if ("1 5 3 7 2\n9".equals(test.getInput().replace("\r\n", "\n"))
                        && "1 3".equals(test.getExpectedOutput().trim())) {
                    test.setExpectedOutput("3 4");
                    repaired = true;
                }
            }
            if (repaired) problemRepository.save(problem);
        });
    }
}
