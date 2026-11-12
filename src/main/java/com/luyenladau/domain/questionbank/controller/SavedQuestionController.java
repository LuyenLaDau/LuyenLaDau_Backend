package com.luyenladau.domain.questionbank.controller;

import com.luyenladau.common.dto.resposne.ApiResponse;
import com.luyenladau.common.exception.*;
import com.luyenladau.domain.auth.repository.UserRepository;
import com.luyenladau.domain.questionbank.entity.SavedQuestion.StudyStatus;
import com.luyenladau.domain.questionbank.service.SavedQuestionService;
import com.luyenladau.domain.questionbank.service.SavedQuestionService.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController @RequestMapping("/me/saved-questions") @RequiredArgsConstructor
public class SavedQuestionController {
    private final SavedQuestionService service;
    private final UserRepository users;
    private Long owner(Authentication auth) {
        if (auth == null || !auth.isAuthenticated()) throw new AppException(ErrorCode.UNAUTHORIZED);
        return users.findByEmail(auth.getName()).filter(user -> user.isEnabled()).map(user -> user.getId())
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED));
    }
    private <T> ApiResponse<T> result(T value) { return ApiResponse.<T>builder().result(value).build(); }

    @GetMapping public ApiResponse<Page<SavedResponse>> list(Authentication auth,
            @RequestParam(required = false) String category, @RequestParam(required = false) String level,
            @RequestParam(required = false) String keyword, @RequestParam(required = false) StudyStatus studyStatus,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "12") int size) {
        return result(service.list(owner(auth), category, level, keyword, studyStatus, page, size));
    }
    @GetMapping("/summary") public ApiResponse<Summary> summary(Authentication auth) { return result(service.summary(owner(auth))); }
    @GetMapping("/ids") public ApiResponse<List<UUID>> ids(Authentication auth, @RequestParam List<UUID> ids) { return result(service.savedIds(owner(auth), ids)); }
    @GetMapping("/{questionId}") public ApiResponse<SavedResponse> get(Authentication auth, @PathVariable UUID questionId) { return result(service.get(owner(auth), questionId)); }
    @PutMapping("/{questionId}") public ApiResponse<SavedResponse> save(Authentication auth, @PathVariable UUID questionId, @Valid @RequestBody SaveRequest body) { return result(service.save(owner(auth), questionId, body)); }
    @DeleteMapping("/{questionId}") public ApiResponse<Void> delete(Authentication auth, @PathVariable UUID questionId) { service.delete(owner(auth), questionId); return result(null); }
}
