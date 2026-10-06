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

    public CvEvaluationResponse rateCv(MultipartFile file, String targetRole, String jobDescription, UUID userId) {
        return rateCv(file, targetRole, jobDescription, null, userId);
    }

    public CvEvaluationResponse rateCv(MultipartFile file, String targetRole, String jobDescription, String fileUrl, UUID userId) {
        CvRateAiResponse aiResponse = aiFeginClient.rateCv(file, targetRole, jobDescription);
        if (aiResponse == null || !"success".equalsIgnoreCase(aiResponse.getStatus()) || aiResponse.getData() == null) {
            String msg = (aiResponse != null && aiResponse.getMessage() != null) ? aiResponse.getMessage() : "Lỗi khi AI phân tích CV";
            throw new RuntimeException(msg);
        }

        CvRateAiResponse.CvRateData data = aiResponse.getData();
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

        CvEvaluation evaluation = CvEvaluation.builder()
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
                .fileUrl(fileUrl)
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
                .fileUrl(saved.getFileUrl())
                .createdAt(DATE_FORMATTER.format(saved.getCreatedAt()))
                .build();
    }

    public List<CvEvaluationHistoryItemResponse> getCvEvaluationHistory(UUID userId) {
        List<CvEvaluation> list;
        if (userId != null) {
            list = cvEvaluationRepository.findByUserIdOrderByCreatedAtDesc(userId);
            if (list.isEmpty()) {
                list = cvEvaluationRepository.findTop30ByOrderByCreatedAtDesc();
            }
        } else {
            list = cvEvaluationRepository.findTop30ByOrderByCreatedAtDesc();
        }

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
                    .fileSize(e.getFileSize() != null ? e.getFileSize() : "1.0 MB")
                    .date(DATE_FORMATTER.format(e.getCreatedAt()))
                    .totalScore(e.getTotalScore())
                    .maxScore(100.0)
                    .atsScore(e.getAtsScore() != null ? e.getAtsScore() : 80.0)
                    .verdict(e.getVerdict())
                    .verdictType(verdictType)
                    .targetRole(e.getTargetRole())
                    .categories(categories)
                    .build();
        }).collect(Collectors.toList());
    }

    public CvEvaluationResponse getCvEvaluationDetail(UUID id) {
        CvEvaluation e = cvEvaluationRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy bản đánh giá CV với ID: " + id));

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
                .fileUrl(e.getFileUrl())
                .createdAt(DATE_FORMATTER.format(e.getCreatedAt()))
                .build();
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
}

