package com.luyenladau.domain.codeexecution;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ProblemSeedTest {
    @Test
    void everyTwoSumExpectedPairActuallyAddsUpToTarget() throws Exception {
        try (var stream = getClass().getResourceAsStream("/db/seed/problems.json")) {
            for (var problem : new ObjectMapper().readTree(stream)) {
                if (!"#001".equals(problem.path("code").asText())) continue;
                for (var tc : problem.path("testCases")) {
                    String[] lines = tc.path("input").asText().split("\n");
                    String[] nums = lines[0].split(" ");
                    String[] indices = tc.path("expectedOutput").asText().split(" ");
                    int i = Integer.parseInt(indices[0]);
                    int j = Integer.parseInt(indices[1]);
                    assertThat(i).isLessThan(j);
                    assertThat(Integer.parseInt(nums[i]) + Integer.parseInt(nums[j]))
                            .as("Two Sum case %s", tc.path("orderIndex"))
                            .isEqualTo(Integer.parseInt(lines[1]));
                }
            }
        }
    }
}
