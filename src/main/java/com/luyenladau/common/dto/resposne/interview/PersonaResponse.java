package com.luyenladau.common.dto.resposne.interview;

import com.luyenladau.domain.interview.enums.PersonaDifficulty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * DTO returned by GET /interviews/personas.
 * Contains all fields the FE needs — no raw entity fields (id, systemPrompt, createdAt) exposed.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PersonaResponse {
    /** UPPER_SNAKE_CASE code — used as primary key in all API calls */
    private String code;
    private String name;
    private String description;
    /** Display role label e.g. "Technical Interviewer" */
    private String role;
    /** Difficulty level: HIGH | MED | LOW */
    private PersonaDifficulty difficulty;
    /** Topic tags */
    private List<String> tags;
    /** Focus area chips */
    private List<String> focusAreas;
    /** Public URL to persona avatar image */
    private String avatarUrl;
}
