package com.luyenladau.domain.evaluation.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.luyenladau.common.dto.request.ai.ScenarioARequest;
import com.luyenladau.common.dto.request.ai.ScenarioBRequest;
import com.luyenladau.common.dto.resposne.ai.CvRateAiResponse;
import com.luyenladau.common.dto.resposne.ai.ScenarioAResponse;
import com.luyenladau.common.dto.resposne.ai.ScenarioBResponse;
import com.luyenladau.domain.evaluation.dto.CvEvaluationHistoryItemResponse;
import com.luyenladau.domain.evaluation.dto.CvEvaluationResponse;
import com.luyenladau.domain.evaluation.entity.CvEvaluation;
import com.luyenladau.domain.evaluation.repository.CvEvaluationRepository;
import com.luyenladau.integration.ai.client.AiFeginClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import com.luyenladau.domain.evaluation.dto.CvPresignUploadResponse;
import com.luyenladau.integration.cloudinary.CloudinaryService;

@Slf4j
@Service
@RequiredArgsConstructor
public class EvaluationService {

    private final AiFeginClient aiFeginClient;
    private final CvEvaluationRepository cvEvaluationRepository;
    private final ObjectMapper objectMapper;
    private final CloudinaryService cloudinaryService;
    private final java.util.Set<Long> scanningOwners = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter
            .ofPattern("dd MMM yyyy")
            .withZone(ZoneId.systemDefault());

    public CvPresignUploadResponse generateCvPresignUpload() {
        return cloudinaryService.generatePresignedUpload();
    }

    public ScenarioAResponse processScenarioAEvaluation(ScenarioARequest scenarioARequest) {
        return aiFeginClient.evaluateScenarioA(scenarioARequest);
    }

    public ScenarioBResponse processScenarioBEvaluation(ScenarioBRequest scenarioBRequest) {
        return aiFeginClient.evaluateScenarioB(scenarioBRequest);
    }

    public CvEvaluationResponse rateCv(MultipartFile file, String targetRole, String jobDescription, Long userId) {
        return rateCv(file, targetRole, jobDescription, null, userId);
    }

    public CvEvaluationResponse rateCv(MultipartFile file, String targetRole, String jobDescription, String fileUrl, Long userId) {
        return rateCv(file, targetRole, jobDescription, fileUrl, userId, null);
    }

    public CvEvaluationResponse rateCv(MultipartFile file, String targetRole, String jobDescription, String fileUrl, Long userId, UUID requestId) {
        if (userId == null) throw new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.UNAUTHORIZED);
        if (!scanningOwners.add(userId)) throw new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.AI_UNAVAILABLE);
        try { return rateCvOnce(file, targetRole, jobDescription, userId, requestId); }
        finally { scanningOwners.remove(userId); }
    }

    private CvEvaluationResponse rateCvOnce(MultipartFile file, String targetRole, String jobDescription, Long userId, UUID requestId) {
        if (userId == null) throw new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.UNAUTHORIZED);
        String name = java.util.Objects.toString(file.getOriginalFilename(), "").toLowerCase(java.util.Locale.ROOT);
        if (file.isEmpty() || file.getSize() > 10L * 1024 * 1024 || !(name.endsWith(".pdf") || name.endsWith(".docx"))) {
            throw new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.INVALID_REQUEST);
        }
        if (requestId != null) {
            var existing = cvEvaluationRepository.findByRequestIdAndUserId(requestId, userId);
            if (existing.isPresent()) return getCvEvaluationDetail(existing.get().getId(), userId);
        }
        CvRateAiResponse aiResponse;
        try { aiResponse = aiFeginClient.rateCv(file, targetRole, jobDescription); }
        catch (Exception error) { throw new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.AI_UNAVAILABLE); }
        if (aiResponse == null || !"success".equalsIgnoreCase(aiResponse.getStatus()) || aiResponse.getData() == null) {
            String msg = (aiResponse != null && aiResponse.getMessage() != null) ? aiResponse.getMessage() : "Lỗi khi AI phân tích CV";
            throw new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.AI_UNAVAILABLE);
        }

        CvRateAiResponse.CvRateData data = aiResponse.getData();
        if (!validScore(data.getTotalScore()) || !validScore(data.getHardSkillScore())
                || !validScore(data.getExperienceScore()) || !validScore(data.getAtsScore())) {
            throw new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.AI_UNAVAILABLE);
        }
        String rubricsJson = toJson(data.getRubrics());
        String cvStructuredJson = toJson(data.getCvStructured());
        String annotationsJson = toJson(data.getAnnotations());

        String sizeFormatted = String.format("%.1f MB", file.getSize() / (1024.0 * 1024.0));
        String candidateName = "Ứng viên";
        if (data.getCvStructured() != null) {
            try {
                // Extract candidate name if available
                var node = objectMapper.valueToTree(data.getCvStructured());
                if (node.has("candidate") && node.get("candidate").has("name")) {
                    candidateName = node.get("candidate").get("name").asText();
                }
            } catch (Exception ignored) {}
        }

        byte[] original;
        try { original = file.getBytes(); }
        catch (java.io.IOException error) { throw new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.INVALID_REQUEST); }
        CvEvaluation evaluation = CvEvaluation.builder()
                .requestId(requestId).fileContent(original)
                .userId(userId)
                .candidateName(candidateName)
                .fileName(file.getOriginalFilename())
                .fileSize(sizeFormatted)
                .targetRole(targetRole)
                .jobDescription(jobDescription)
                .totalScore(data.getTotalScore())
                .hardSkillScore(data.getHardSkillScore())
                .experienceScore(data.getExperienceScore())
                .atsScore(data.getAtsScore())
                .verdict(data.getVerdict())
                .verdictNote(data.getVerdictNote())
                .rubricsJson(rubricsJson)
                .cvStructuredJson(cvStructuredJson)
                .annotationsJson(annotationsJson)
                .fileUrl(null)
                .build();

        CvEvaluation saved = cvEvaluationRepository.save(evaluation);

        return CvEvaluationResponse.builder()
                .id(saved.getId().toString())
                .fileName(saved.getFileName())
                .candidateName(saved.getCandidateName())
                .targetRole(saved.getTargetRole())
                .jobDescription(saved.getJobDescription())
                .totalScore(saved.getTotalScore())
                .hardSkillScore(saved.getHardSkillScore())
                .experienceScore(saved.getExperienceScore())
                .atsScore(saved.getAtsScore())
                .verdict(saved.getVerdict())
                .verdictNote(saved.getVerdictNote())
                .rubrics(data.getRubrics())
                .cvStructured(data.getCvStructured())
                .annotations(data.getAnnotations())
                .fileUrl("/evaluations/cv/" + saved.getId() + "/document")
                .createdAt(DATE_FORMATTER.format(saved.getCreatedAt()))
                .build();
    }

    public List<CvEvaluationHistoryItemResponse> getCvEvaluationHistory(Long userId) {
        if (userId == null) throw new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.UNAUTHORIZED);
        var list = cvEvaluationRepository.findHistory(userId);

        return list.stream().map(e -> {
            String verdictType = "success";
            if ("Cần cải thiện".equalsIgnoreCase(e.getVerdict()) || "Requires Revision".equalsIgnoreCase(e.getVerdict())) {
                verdictType = "warning";
            } else if ("Không đạt".equalsIgnoreCase(e.getVerdict())) {
                verdictType = "error";
            }

            Object categories = null;
            if (e.getRubricsJson() != null) {
                try {
                    categories = objectMapper.readValue(e.getRubricsJson(), Object.class);
                } catch (Exception ignored) {}
            }

            return CvEvaluationHistoryItemResponse.builder()
                    .id(e.getId().toString())
                    .candidateName(e.getCandidateName() != null ? e.getCandidateName() : "Ứng viên")
                    .fileName(e.getFileName())
                    .fileSize(e.getFileSize() != null ? e.getFileSize() : "Chưa lưu kích thước")
                    .date(DATE_FORMATTER.format(e.getCreatedAt()))
                    .totalScore(e.getTotalScore())
                    .maxScore(100.0)
                    .atsScore(e.getAtsScore())
                    .verdict(e.getVerdict())
                    .verdictType(verdictType)
                    .targetRole(e.getTargetRole())
                    .categories(categories)
                    .build();
        }).collect(Collectors.toList());
    }

    public CvEvaluationResponse getCvEvaluationDetail(UUID id, Long userId) {
        CvEvaluation e = cvEvaluationRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.CV_EVALUATION_NOT_FOUND));

        Object rubrics = null;
        Object cvStructured = null;
        Object annotations = null;

        try {
            if (e.getRubricsJson() != null) {
                rubrics = objectMapper.readValue(e.getRubricsJson(), Object.class);
            }
            if (e.getCvStructuredJson() != null) {
                cvStructured = objectMapper.readValue(e.getCvStructuredJson(), Object.class);
            }
            if (e.getAnnotationsJson() != null) {
                annotations = objectMapper.readValue(e.getAnnotationsJson(), Object.class);
            }
        } catch (Exception ex) {
            log.warn("Failed to parse stored JSON for CV evaluation {}: {}", id, ex.getMessage());
        }

        return CvEvaluationResponse.builder()
                .id(e.getId().toString())
                .fileName(e.getFileName())
                .candidateName(e.getCandidateName())
                .targetRole(e.getTargetRole())
                .jobDescription(e.getJobDescription())
                .totalScore(e.getTotalScore())
                .hardSkillScore(e.getHardSkillScore())
                .experienceScore(e.getExperienceScore())
                .atsScore(e.getAtsScore())
                .verdict(e.getVerdict())
                .verdictNote(e.getVerdictNote())
                .rubrics(rubrics)
                .cvStructured(cvStructured)
                .annotations(annotations)
                .fileUrl(e.getFileContent() == null ? null : "/evaluations/cv/" + e.getId() + "/document")
                .createdAt(DATE_FORMATTER.format(e.getCreatedAt()))
                .build();
    }

    public CvEvaluation getDocument(UUID id, Long userId) {
        CvEvaluation document = cvEvaluationRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.CV_EVALUATION_NOT_FOUND));
        if (document.getFileContent() == null) throw new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.CV_EVALUATION_NOT_FOUND);
        return document;
    }

    private String toJson(Object obj) {
        if (obj == null) return null;
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize object to JSON: {}", e.getMessage());
            return null;
        }
    }

    private boolean validScore(Double score) {
        return score != null && Double.isFinite(score) && score >= 0 && score <= 100;
    }
}
