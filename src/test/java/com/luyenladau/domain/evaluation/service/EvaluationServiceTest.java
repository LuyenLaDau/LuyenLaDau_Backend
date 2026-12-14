package com.luyenladau.domain.evaluation.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.luyenladau.common.dto.resposne.ai.CvRateAiResponse;
import com.luyenladau.common.exception.AppException;
import com.luyenladau.common.exception.ErrorCode;
import com.luyenladau.domain.evaluation.entity.CvEvaluation;
import com.luyenladau.domain.evaluation.repository.CvEvaluationRepository;
import com.luyenladau.integration.ai.client.AiFeginClient;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@ExtendWith(MockitoExtension.class)
class EvaluationServiceTest {
    @Mock AiFeginClient ai;
    @Mock CvEvaluationRepository repository;
    @Mock CloudinaryCvStorage cloudinaryStorage;
    EvaluationService service;
    MockMultipartFile file = new MockMultipartFile("file", "cv.pdf", "application/pdf", "%PDF-private CV".getBytes());

    @BeforeEach void setup() { service = new EvaluationService(ai, repository, new ObjectMapper(), cloudinaryStorage); }

    @Test void anonymousHistoryDoesNotFallBackToEveryUsersCv() {
        assertThrows(AppException.class, () -> service.getCvEvaluationHistory(null));
        verifyNoInteractions(repository);
    }
    @Test void emptyOwnedHistoryStaysEmpty() {
        when(repository.findHistory(42L)).thenReturn(List.of());
        assertTrue(service.getCvEvaluationHistory(42L).isEmpty());
        verify(repository, never()).findAll();
    }
    @Test void foreignCvCannotBeReadOrDownloaded() {
        UUID id = UUID.randomUUID();
        assertThrows(AppException.class, () -> service.getCvEvaluationDetail(id, 42L));
        assertThrows(AppException.class, () -> service.getDocument(id, 42L));
        verify(repository, times(2)).findByIdAndUserId(id, 42L);
    }
    @Test void unavailableAiDoesNotSaveFakeScore() {
        when(ai.rateCv(any(), any(), any())).thenThrow(new RuntimeException("offline"));
        assertThrows(AppException.class, () -> service.rateCv(file, "Backend", "SQL", 42L));
        verify(repository, never()).save(any());
    }
    @Test void missingAiScoreCannotBecomeACompletedEvaluation() {
        when(ai.rateCv(any(), any(), any())).thenReturn(CvRateAiResponse.builder().status("success")
                .data(CvRateAiResponse.CvRateData.builder().totalScore(75.0).build()).build());
        assertThrows(AppException.class, () -> service.rateCv(file, "Backend", "SQL", 42L));
        verify(repository, never()).save(any());
    }
    @Test void documentErrorsRemainDistinctFromUnavailableAiAndNeverSaveScores() throws Exception {
        for (String reason : List.of("CV_INVALID_DOCUMENT", "CV_TEXT_UNREADABLE")) {
            var response = new ObjectMapper().readValue("{\"status\":\"error\",\"error_code\":\"" + reason
                    + "\",\"message\":\"private upstream detail\"}", CvRateAiResponse.class);
            when(ai.rateCv(any(), any(), any())).thenReturn(response);
            var failure = assertThrows(AppException.class, () -> service.rateCv(file, "Backend", "SQL", 42L));
            assertEquals(ErrorCode.valueOf(reason), failure.getErrorCode());
            assertEquals(422, failure.getErrorCode().getStatusCode().value());
            assertFalse(failure.getMessage().contains("private upstream detail"));
        }
        verify(repository, never()).save(any());
    }
    @Test void inferenceErrorsRemainUnavailableInsteadOfBecomingDocumentErrors() {
        when(ai.rateCv(any(), any(), any())).thenReturn(CvRateAiResponse.builder().status("error")
                .errorCode("CV_GRADING_FAILED").message("private upstream detail").build());
        assertEquals(ErrorCode.AI_UNAVAILABLE, assertThrows(AppException.class,
                () -> service.rateCv(file, "Backend", "SQL", 42L)).getErrorCode());
        verify(repository, never()).save(any());
    }
    @Test void storesPrivateOriginalAndIgnoresCallerHostedUrl() throws Exception {
        when(ai.rateCv(any(), any(), any())).thenReturn(CvRateAiResponse.builder().status("success").data(
                CvRateAiResponse.CvRateData.builder().totalScore(67.0).hardSkillScore(60.0).experienceScore(70.0).atsScore(80.0).build()).build());
        when(repository.save(any())).thenAnswer(i -> { CvEvaluation e = i.getArgument(0); e.setId(UUID.randomUUID()); return e; });
        var response = service.rateCv(file, "Backend", "SQL", "https://untrusted.test/cv.pdf", 42L);
        var capture = ArgumentCaptor.forClass(CvEvaluation.class);
        verify(repository).save(capture.capture());
        assertEquals(42L, capture.getValue().getUserId());
        assertArrayEquals(file.getBytes(), capture.getValue().getFileContent());
        assertNull(capture.getValue().getFileUrl());
        assertEquals("/evaluations/cv/" + response.getId() + "/document", response.getFileUrl());
    }
    @Test void retryWithSameRequestReturnsSavedResultWithoutCallingAi() throws Exception {
        UUID request = UUID.randomUUID(), id = UUID.randomUUID();
        CvEvaluation existing = CvEvaluation.builder().id(id).userId(42L).fileContent(file.getBytes()).build();
        when(repository.findByRequestIdAndUserId(request, 42L)).thenReturn(Optional.of(existing));
        when(repository.findByIdAndUserId(id, 42L)).thenReturn(Optional.of(existing));
        assertEquals(id.toString(), service.rateCv(file, "Backend", "SQL", null, 42L, request).getId());
        verifyNoInteractions(ai);
    }

    @Test void guestCanStoreExistingOriginalWithoutAnotherAiCall() throws Exception {
        UUID id = UUID.randomUUID(), guest = UUID.randomUUID();
        var evaluation = CvEvaluation.builder().id(id).guestId(guest).trialStatus("SUCCEEDED")
                .fileName("cv.pdf").fileContent(file.getBytes()).build();
        when(repository.findByIdAndGuestId(id, guest)).thenReturn(Optional.of(evaluation));
        when(cloudinaryStorage.uploadTrial(eq(id), eq("cv.pdf"), any())).thenReturn(Optional.of("https://res.cloudinary.com/test/raw/authenticated/cv.pdf"));
        assertTrue(service.storeTrialCv(id, guest));
        assertTrue(service.storeTrialCv(id, guest));
        verify(cloudinaryStorage, times(1)).uploadTrial(eq(id), eq("cv.pdf"), any());
        verifyNoInteractions(ai);
    }

    @Test void foreignGuestCannotUploadAnotherGuestsOriginal() {
        assertThrows(AppException.class, () -> service.storeTrialCv(UUID.randomUUID(), UUID.randomUUID()));
        verifyNoInteractions(cloudinaryStorage, ai);
    }
}
