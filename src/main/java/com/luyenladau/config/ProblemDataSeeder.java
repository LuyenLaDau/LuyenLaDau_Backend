package com.luyenladau.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.luyenladau.common.enums.Difficulty;
import com.luyenladau.domain.codeexecution.entity.Problem;
import com.luyenladau.domain.codeexecution.entity.TestCase;
import com.luyenladau.domain.codeexecution.repository.ProblemRepository;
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
 * Seeds the database with coding problems on first startup.
 * Reads problem definitions from db/seed/problems.json.
 * Skips problems that already exist (by code).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ProblemDataSeeder implements CommandLineRunner {

    private final ProblemRepository problemRepository;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional
    public void run(String... args) throws Exception {
        ClassPathResource resource = new ClassPathResource("db/seed/problems.json");
        if (!resource.exists()) {
            log.warn("Seed file db/seed/problems.json not found — skipping seeding.");
            return;
        }

        try (InputStream is = resource.getInputStream()) {
            List<Map<String, Object>> problems = objectMapper.readValue(is,
                    objectMapper.getTypeFactory().constructCollectionType(List.class, Map.class));

            int created = 0;
            int updated = 0;
            for (Map<String, Object> pMap : problems) {
                String code = (String) pMap.get("code");
                var existingOpt = problemRepository.findByCode(code);

                if (existingOpt.isPresent()) {
                    // Fully sync existing problem with seed data
                    Problem existing = existingOpt.get();
                    boolean changed = false;

                    // Update boilerplate code
                    String newBoilerplate = objectMapper.writeValueAsString(pMap.get("languages"));
                    if (!newBoilerplate.equals(existing.getBoilerplateCode())) {
                        existing.setBoilerplateCode(newBoilerplate);
                        changed = true;
                    }

                    // Update description, examples, constraints
                    String newDescription = (String) pMap.get("description");
                    if (newDescription != null && !newDescription.equals(existing.getDescription())) {
                        existing.setDescription(newDescription);
                        changed = true;
                    }
                    String newExamples = objectMapper.writeValueAsString(pMap.get("examples"));
                    if (!newExamples.equals(existing.getExamples())) {
                        existing.setExamples(newExamples);
                        changed = true;
                    }
                    String newConstraints = objectMapper.writeValueAsString(pMap.get("constraints"));
                    if (!newConstraints.equals(existing.getConstraints())) {
                        existing.setConstraints(newConstraints);
                        changed = true;
                    }

                    // Rebuild test cases from seed data
                    @SuppressWarnings("unchecked")
                    List<Map<String, Object>> seedTestCases = (List<Map<String, Object>>) pMap.get("testCases");
                    if (seedTestCases != null) {
                        existing.getTestCases().clear();
                        for (Map<String, Object> tcMap : seedTestCases) {
                            TestCase tc = TestCase.builder()
                                    .problem(existing)
                                    .input((String) tcMap.get("input"))
                                    .expectedOutput((String) tcMap.get("expectedOutput"))
                                    .isHidden(Boolean.TRUE.equals(tcMap.get("isHidden")))
                                    .orderIndex((Integer) tcMap.getOrDefault("orderIndex", 0))
                                    .build();
                            existing.getTestCases().add(tc);
                        }
                        changed = true;
                    }

                    if (changed) {
                        problemRepository.save(existing);
                        updated++;
                        log.info("Updated problem: {} — {}", code, existing.getTitle());
                    }
                    continue;
                }

                Problem problem = Problem.builder()
                        .code(code)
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
                log.info("Seeded problem: {} — {}", code, problem.getTitle());
            }

            if (created > 0 || updated > 0) {
                log.info("✅ Seeded {} new, updated {} existing problem(s).", created, updated);
            } else {
                log.info("All problems already seeded — nothing to do.");
            }
        } catch (Exception e) {
            log.error("Failed to seed problems: {}", e.getMessage(), e);
        }
    }
}
