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

@Slf4j
@Service
@RequiredArgsConstructor
public class EvaluationService {

    private final AiFeginClient aiFeginClient;
    private final CvEvaluationRepository cvEvaluationRepository;
    private final ObjectMapper objectMapper;
    private final CloudinaryCvStorage cloudinaryStorage;
    private final java.util.Set<Long> scanningOwners = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter
            .ofPattern("dd MMM yyyy")
            .withZone(ZoneId.systemDefault());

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
        try { return rateCvOnce(file, targetRole, jobDescription, userId, requestId, null, null); }
        finally { scanningOwners.remove(userId); }
    }

    public CvEvaluationResponse rateCvTrial(MultipartFile file, String targetRole, String jobDescription, UUID guestId, UUID requestId) {
        if (guestId == null || requestId == null) throw new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.UNAUTHORIZED);
        String name = java.util.Objects.toString(file.getOriginalFilename(), "").toLowerCase(java.util.Locale.ROOT);
        if (file.isEmpty() || file.getSize() > 10L * 1024 * 1024 || !(name.endsWith(".pdf") || name.endsWith(".docx")))
            throw new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.INVALID_REQUEST);
        String hash;
        try {
            var digest = java.security.MessageDigest.getInstance("SHA-256");
            digest.update(file.getBytes()); digest.update((targetRole + "\n" + java.util.Objects.toString(jobDescription, "")).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            hash = java.util.HexFormat.of().formatHex(digest.digest());
        } catch (Exception error) { throw new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.INVALID_REQUEST); }
        var existing = cvEvaluationRepository.findByGuestId(guestId);
        if (existing.isPresent()) {
            var saved = existing.get();
            if (!requestId.equals(saved.getRequestId()))
                throw new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.TRIAL_ALREADY_USED);
            if (!hash.equals(saved.getTrialInputHash()))
                throw new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.TRIAL_REQUEST_CONFLICT);
            if ("SUCCEEDED".equals(saved.getTrialStatus())) return getCvEvaluationDetail(saved.getId(), guestId);
            throw new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.TRIAL_UNAVAILABLE);
        }
        CvEvaluation reservation = CvEvaluation.builder().guestId(guestId).requestId(requestId).trialInputHash(hash)
                .trialStatus("RESERVED").trialUpdatedAt(java.time.Instant.now()).fileName(file.getOriginalFilename())
                .targetRole(targetRole).jobDescription(jobDescription).build();
        try { reservation = cvEvaluationRepository.saveAndFlush(reservation); }
        catch (org.springframework.dao.DataIntegrityViolationException raced) {
            throw new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.TRIAL_ALREADY_USED);
        }
        reservation.setTrialStatus("DISPATCHED"); reservation.setTrialUpdatedAt(java.time.Instant.now());
        reservation = cvEvaluationRepository.saveAndFlush(reservation);
        try { return rateCvOnce(file, targetRole, jobDescription, null, requestId, guestId, reservation); }
        catch (RuntimeException failure) {
            reservation.setTrialStatus("UNKNOWN"); reservation.setTrialUpdatedAt(java.time.Instant.now());
            cvEvaluationRepository.save(reservation);
            throw failure;
        }
    }

    private CvEvaluationResponse rateCvOnce(MultipartFile file, String targetRole, String jobDescription, Long userId, UUID requestId,
                                             UUID guestId, CvEvaluation reservation) {
        if (userId == null && guestId == null) throw new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.UNAUTHORIZED);
        String name = java.util.Objects.toString(file.getOriginalFilename(), "").toLowerCase(java.util.Locale.ROOT);
        if (file.isEmpty() || file.getSize() > 10L * 1024 * 1024 || !(name.endsWith(".pdf") || name.endsWith(".docx"))) {
            throw new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.INVALID_REQUEST);
        }
        if (userId != null && requestId != null) {
            var existing = cvEvaluationRepository.findByRequestIdAndUserId(requestId, userId);
            if (existing.isPresent()) return getCvEvaluationDetail(existing.get().getId(), userId);
        }
        CvRateAiResponse aiResponse;
        try { aiResponse = aiFeginClient.rateCv(file, targetRole, jobDescription); }
        catch (Exception error) {
            log.warn("CV evaluation request failed: upstreamStatus={}, exception={}",
                    error instanceof feign.FeignException upstream ? upstream.status() : null, error.getClass().getSimpleName());
            throw new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.AI_UNAVAILABLE);
        }
        if (aiResponse == null || !"success".equalsIgnoreCase(aiResponse.getStatus()) || aiResponse.getData() == null) {
            String reason = aiResponse == null ? null : aiResponse.getErrorCode();
            if ("CV_INVALID_DOCUMENT".equals(reason))
                throw new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.CV_INVALID_DOCUMENT);
            if ("CV_TEXT_UNREADABLE".equals(reason))
                throw new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.CV_TEXT_UNREADABLE);
            log.warn("CV evaluation did not produce a result: hasResponse={}, hasData={}", aiResponse != null, aiResponse != null && aiResponse.getData() != null);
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
        CvEvaluation evaluation = reservation != null ? reservation : CvEvaluation.builder()
                .requestId(requestId).userId(userId).build();
        evaluation.setFileContent(original);
        evaluation.setGuestId(guestId);
        evaluation.setTrialStatus("SUCCEEDED");
        evaluation.setTrialUpdatedAt(java.time.Instant.now());
        evaluation.setCandidateName(candidateName);
        evaluation.setFileName(file.getOriginalFilename());
        evaluation.setFileSize(sizeFormatted);
        evaluation.setTargetRole(targetRole);
        evaluation.setJobDescription(jobDescription);
        evaluation.setTotalScore(data.getTotalScore());
        evaluation.setHardSkillScore(data.getHardSkillScore());
        evaluation.setExperienceScore(data.getExperienceScore());
        evaluation.setAtsScore(data.getAtsScore());
        evaluation.setVerdict(data.getVerdict());
        evaluation.setVerdictNote(data.getVerdictNote());
        evaluation.setRubricsJson(rubricsJson);
        evaluation.setCvStructuredJson(cvStructuredJson);
        evaluation.setAnnotationsJson(annotationsJson);
        evaluation.setFileUrl(null);

        CvEvaluation saved = cvEvaluationRepository.save(evaluation);
        if (guestId != null) {
            try { storeTrialCv(saved.getId(), guestId); }
            catch (RuntimeException unavailable) {
                // Keep the completed AI result and private original; storage can be retried without another AI call.
                log.warn("Trial CV cloud storage unavailable for evaluation {}", saved.getId());
            }
        }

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
                .fileUrl((guestId == null ? "/evaluations/cv/" : "/trials/cv/") + saved.getId() + "/document")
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

    public CvEvaluationResponse getCvEvaluationDetail(UUID id, UUID guestId) {
        CvEvaluation e = cvEvaluationRepository.findByIdAndGuestId(id, guestId)
                .filter(item -> "SUCCEEDED".equals(item.getTrialStatus()))
                .orElseThrow(() -> new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.CV_EVALUATION_NOT_FOUND));
        Object rubrics = null, cvStructured = null, annotations = null;
        try {
            if (e.getRubricsJson() != null) rubrics = objectMapper.readValue(e.getRubricsJson(), Object.class);
            if (e.getCvStructuredJson() != null) cvStructured = objectMapper.readValue(e.getCvStructuredJson(), Object.class);
            if (e.getAnnotationsJson() != null) annotations = objectMapper.readValue(e.getAnnotationsJson(), Object.class);
        } catch (Exception ignored) {}
        return CvEvaluationResponse.builder().id(e.getId().toString()).fileName(e.getFileName()).candidateName(e.getCandidateName())
                .targetRole(e.getTargetRole()).jobDescription(e.getJobDescription()).totalScore(e.getTotalScore())
                .hardSkillScore(e.getHardSkillScore()).experienceScore(e.getExperienceScore()).atsScore(e.getAtsScore())
                .verdict(e.getVerdict()).verdictNote(e.getVerdictNote()).rubrics(rubrics).cvStructured(cvStructured)
                .annotations(annotations).fileUrl(e.getFileContent() == null ? null : "/trials/cv/" + e.getId() + "/document")
                .createdAt(DATE_FORMATTER.format(e.getCreatedAt())).build();
    }

    public CvEvaluation getTrialDocument(UUID id, UUID guestId) {
        CvEvaluation document = cvEvaluationRepository.findByIdAndGuestId(id, guestId)
                .filter(item -> "SUCCEEDED".equals(item.getTrialStatus()))
                .orElseThrow(() -> new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.CV_EVALUATION_NOT_FOUND));
        if (document.getFileContent() == null) throw new com.luyenladau.common.exception.AppException(com.luyenladau.common.exception.ErrorCode.CV_EVALUATION_NOT_FOUND);
        return document;
    }

    public boolean storeTrialCv(UUID id, UUID guestId) {
        CvEvaluation document = getTrialDocument(id, guestId);
        if (document.getFileUrl() != null) return true;
        var url = cloudinaryStorage.uploadTrial(id, document.getFileName(), document.getFileContent());
        if (url.isEmpty()) return false;
        document.setFileUrl(url.get());
        cvEvaluationRepository.save(document);
        return true;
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
