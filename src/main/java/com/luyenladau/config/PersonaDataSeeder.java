package com.luyenladau.config;

import com.luyenladau.domain.interview.entity.Persona;
import com.luyenladau.domain.interview.enums.PersonaDifficulty;
import com.luyenladau.domain.interview.repository.PersonaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class PersonaDataSeeder implements CommandLineRunner {
    private final PersonaRepository personas;

    @Override
    @Transactional
    public void run(String... args) {
        seed("STRICT_TECH_LEAD", "Strict Tech Lead", "Phỏng vấn kỹ thuật chuyên sâu", "Technical Interviewer", PersonaDifficulty.HIGH,
                "[\"Java\",\"Backend\"]", "[\"Technical Depth\",\"Problem Solving\"]", "/avatars/strict-tech-lead.png");
        seed("BEHAVIORAL_HR", "Behavioral HR", "Kinh nghiệm, giao tiếp và phối hợp nhóm", "HR Interviewer", PersonaDifficulty.LOW,
                "[\"Communication\",\"Behavioral\"]", "[\"Communication\",\"Culture Fit\"]", "/avatars/behavioral-hr.png");
        seed("SYSTEM_DESIGN_ENGINEER", "System Design Engineer", "Thiết kế hệ thống và đánh đổi kiến trúc", "System Design Interviewer", PersonaDifficulty.HIGH,
                "[\"Architecture\",\"Distributed Systems\"]", "[\"System Design\",\"Scalability\"]", "/avatars/system-design-engineer.png");
        seed("PRODUCT_MANAGER", "Product Manager", "Tư duy sản phẩm và ưu tiên công việc", "Product Interviewer", PersonaDifficulty.MED,
                "[\"Product\",\"Prioritization\"]", "[\"Product Thinking\",\"Communication\"]", "/avatars/product-manager.png");
    }

    private void seed(String code, String name, String description, String role, PersonaDifficulty difficulty,
                      String tags, String focus, String avatar) {
        if (personas.findByCode(code).isPresent()) return;
        personas.save(Persona.builder().code(code).name(name).description(description).role(role).difficulty(difficulty)
                .tags(tags).focusAreas(focus).avatarUrl(avatar).systemPrompt(description).build());
    }
}
