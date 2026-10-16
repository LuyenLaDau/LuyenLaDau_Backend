package com.luyenladau.common.dto.resposne.questionbank;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Aggregated filter options for the question bank UI dropdowns.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QuestionBankFiltersResponse {
    private List<String> categories;
    private List<String> levels;
    private List<String> domains;
}
