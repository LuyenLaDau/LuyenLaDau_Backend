package com.luyenladau.integration.ai.mapper;

import com.luyenladau.domain.interview.enums.MessageSender;
import com.luyenladau.domain.interview.enums.SeniorityLevel;

/**
 * Centralizes all UPPER → lower conversions when calling the Python AI microservice.
 *
 * <p>The AI BE contract requires lowercase values for persona, seniorityLevel, and sender.
 * Java enums store as UPPER (e.g., FRESHER, USER). This mapper is the single place
 * where that translation happens — never call .toLowerCase() ad-hoc in service code.</p>
 */
public final class AiContractMapper {

    private AiContractMapper() {}

    /**
     * Converts a DB persona code (UPPER_SNAKE) to the AI BE format (lower_snake).
     * e.g. "STRICT_TECH_LEAD" → "strict_tech_lead"
     */
    public static String toAiPersonaCode(String dbCode) {
        if (dbCode == null || dbCode.isBlank()) return "strict_tech_lead";
        return dbCode.toLowerCase();
    }

    /**
     * Converts Java SeniorityLevel enum to AI BE format (lowercase).
     * e.g. SeniorityLevel.FRESHER → "fresher"
     */
    public static String toAiSeniorityLevel(SeniorityLevel level) {
        if (level == null) return "fresher";
        return level.name().toLowerCase();
    }

    /**
     * Converts Java MessageSender enum to AI BE format (lowercase).
     * e.g. MessageSender.USER → "user"
     */
    public static String toAiSender(MessageSender sender) {
        if (sender == null) return "user";
        return sender.name().toLowerCase();
    }
}
