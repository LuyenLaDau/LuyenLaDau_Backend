package com.luyenladau.domain.interview.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.luyenladau.common.dto.request.interview.*;
import com.luyenladau.common.dto.resposne.ai.*;
import com.luyenladau.common.exception.*;
import com.luyenladau.domain.auth.service.CurrentUserService;
import com.luyenladau.domain.interview.entity.*;
import com.luyenladau.domain.interview.enums.*;
import com.luyenladau.domain.interview.repository.*;
import com.luyenladau.integration.ai.client.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import java.util.function.Consumer;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@ExtendWith(MockitoExtension.class)
class InterviewServiceTest {
    @Mock InterviewSessionRepository sessionRepository;
    @Mock SessionMessageRepository messageRepository;
    @Mock SessionFeedbackRepository feedbackRepository;
    @Mock PersonaRepository personaRepository;
    @Mock AiFeginClient aiFeignClient;
    @Mock CurrentUserService currentUser;
    @Mock TransactionTemplate transactions;
    @Mock AiStreamClient streams;
    @InjectMocks InterviewService service;
    final UUID id = UUID.randomUUID();
    final Long owner = 42L;
    final List<SessionMessage> messages = new ArrayList<>();
    Persona persona;
    InterviewSession session;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setup() {
        persona = Persona.builder().id(1).code("STRICT_TECH_LEAD").name("Tech Lead").build();
        session = InterviewSession.builder().id(id).userId(owner).persona(persona).startedAt(Instant.now())
                .targetRole("Engineer").seniorityLevel(SeniorityLevel.SENIOR).durationMinutes(15).build();
        messages.add(SessionMessage.builder().id(1L).session(session).turnIndex(0).sender(MessageSender.PERSONA)
                .content("How do database indexes work?").build());
        lenient().when(currentUser.requireId()).thenReturn(owner);
        lenient().when(sessionRepository.findByIdAndUserId(id, owner)).thenReturn(Optional.of(session));
        lenient().when(sessionRepository.findOwnedForUpdate(id, owner)).thenReturn(Optional.of(session));
        lenient().when(sessionRepository.save(any())).thenAnswer(i -> {
            InterviewSession saved = i.getArgument(0);
            if (saved.getId() == null) saved.setId(UUID.randomUUID());
            return saved;
        });
        lenient().when(messageRepository.findBySessionIdOrderByTurnIndexAsc(any())).thenAnswer(i ->
                messages.stream().filter(m -> m.getSession().getId().equals(i.getArgument(0))).sorted(Comparator.comparing(SessionMessage::getTurnIndex)).toList());
        lenient().when(messageRepository.findFirstBySessionIdAndClientTurnIdAndSender(any(), any(), any())).thenAnswer(i ->
                messages.stream().filter(m -> m.getSession().getId().equals(i.getArgument(0)) && Objects.equals(m.getClientTurnId(), i.getArgument(1))
                        && m.getSender().equals(i.getArgument(2))).findFirst());
        lenient().when(messageRepository.save(any())).thenAnswer(i -> {
            SessionMessage saved = i.getArgument(0);
            if (saved.getId() == null) { saved.setId((long) messages.size() + 1); messages.add(saved); }
            return saved;
        });
        lenient().when(transactions.execute(any())).thenAnswer(i -> ((TransactionCallback<?>) i.getArgument(0)).doInTransaction(new SimpleTransactionStatus()));
        lenient().doAnswer(i -> { ((Consumer<org.springframework.transaction.TransactionStatus>) i.getArgument(0)).accept(new SimpleTransactionStatus()); return null; })
                .when(transactions).executeWithoutResult(any());
    }

    SubmitTurnRequest turn() { return SubmitTurnRequest.builder().clientTurnId(UUID.randomUUID()).candidateAnswer("A B-tree index speeds up indexed lookups.").build(); }

    @Test void cvParserRejectionIsReturnedAsAFileErrorInsteadOfAnAiOutage() {
        var file = new org.springframework.mock.web.MockMultipartFile("file", "cv.pdf", "application/pdf", "test".getBytes());
        when(aiFeignClient.parseCv(file)).thenReturn(CvParseAiResponse.builder()
                .status("error").message("CV cannot be parsed").build());
        var result = service.parseCv(file);
        assertEquals("error", result.getStatus());
        assertTrue(result.getMessage().contains("CV"));
        assertFalse(result.getMessage().contains("AI service unavailable"));
    }

    @Test void cvParserSuccessRequiresNonemptyExtractedText() {
        var file = new org.springframework.mock.web.MockMultipartFile("file", "cv.pdf", "application/pdf", "test".getBytes());
        when(aiFeignClient.parseCv(file)).thenReturn(CvParseAiResponse.builder().status("success").markdownText("  ").build());
        assertThrows(AppException.class, () -> service.parseCv(file));
    }

    @Test void cvParserTransportFailureRemainsAnAiAvailabilityError() {
        var file = new org.springframework.mock.web.MockMultipartFile("file", "cv.pdf", "application/pdf", "test".getBytes());
        when(aiFeignClient.parseCv(file)).thenThrow(new RuntimeException("upstream transport failure"));
        assertEquals(ErrorCode.AI_UNAVAILABLE, assertThrows(AppException.class, () -> service.parseCv(file)).getErrorCode());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void trialSixthAnswerIsAllowedOnlyInTestMode(boolean enabled) {
        UUID guest = UUID.randomUUID();
        session.setUserId(null); session.setGuestId(guest);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "trialTestMode", enabled);
        when(sessionRepository.findGuestOwnedForUpdate(id, guest)).thenReturn(Optional.of(session));
        for (int index = 1; index <= 5; index++) messages.add(SessionMessage.builder()
                .id((long) index + 1).session(session).sender(MessageSender.USER).turnIndex(index)
                .content("Previous answer").deliveryStatus("COMPLETE").build());
        if (enabled) {
            when(aiFeignClient.processInterviewTurn(any())).thenReturn(InterviewTurnAiResponse.builder()
                    .status("success").interviewerReply("Next question?").build());
            assertEquals("Next question?", service.submitTrialTurn(id, turn(), guest).getContent());
        } else {
            assertEquals(ErrorCode.INTERVIEW_CLOSED, assertThrows(AppException.class,
                    () -> service.submitTrialTurn(id, turn(), guest)).getErrorCode());
            verifyNoInteractions(aiFeignClient);
        }
    }

    @Test void foreignSessionIsNotReadable() {
        assertThrows(AppException.class, () -> service.getSessionDetail(UUID.randomUUID()));
        verifyNoInteractions(aiFeignClient);
    }

    @Test void repeatedStartRequestReturnsOwnedSessionWithoutAnotherAiCall() {
        UUID request = UUID.randomUUID();
        when(sessionRepository.findByStartRequestIdAndUserId(request, owner)).thenReturn(Optional.of(session));
        assertEquals(id, service.startSession(StartInterviewSessionRequest.builder().startRequestId(request).build()).getSessionId());
        verifyNoInteractions(aiFeignClient);
    }

    @Test void reloadRecoversAWorkerThatDiedBeforeCompletingTheTurn() {
        UUID turn = UUID.randomUUID();
        session.setPendingTurnId(turn); session.setPendingTurnAt(Instant.now().minusSeconds(400));
        messages.add(SessionMessage.builder().id(2L).session(session).sender(MessageSender.USER).turnIndex(1)
                .clientTurnId(turn).content("My saved answer survives a server restart.").deliveryStatus("PENDING").build());
        var detail = service.getSessionDetail(id);
        assertNull(detail.getPendingTurnId());
        assertEquals("INTERRUPTED", messages.get(1).getDeliveryStatus());
        assertTrue(detail.getMessages().get(1).getContent().contains("survives"));
    }

    @Test void startUsesAuthenticatedOwnerAndRetainsContext() {
        when(personaRepository.findByCode(persona.getCode())).thenReturn(Optional.of(persona));
        when(aiFeignClient.startInterviewSession(any())).thenReturn(InterviewStartAiResponse.builder()
                .status("success").greeting("Hello").firstQuestion("Tell me about your project?").build());
        var result = service.startSession(StartInterviewSessionRequest.builder().personaCode(persona.getCode())
                .cvMarkdown("Actual CV").plainTextNotes("Focus on transactions").durationMinutes(30).language("en").build());
        assertEquals(owner, result.getUserId());
        assertEquals(30, result.getDurationMinutes());
        assertTrue(result.getJobDescription().contains("Focus on transactions"));
        var captor = ArgumentCaptor.forClass(InterviewSession.class);
        verify(sessionRepository).save(captor.capture());
        assertEquals("Actual CV", captor.getValue().getCvMarkdown());
    }

    @Test void unavailableAiDoesNotCreateFakeOpeningSession() {
        when(personaRepository.findByCode(persona.getCode())).thenReturn(Optional.of(persona));
        when(aiFeignClient.startInterviewSession(any())).thenThrow(new RuntimeException("offline"));
        assertThrows(AppException.class, () -> service.startSession(StartInterviewSessionRequest.builder().personaCode(persona.getCode()).build()));
        verify(sessionRepository, never()).save(any());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"chat", "voice"})
    void chatAndVoiceUseIdenticalOpeningModelContextAndPersistedQuestion(String mode) {
        when(personaRepository.findByCode(persona.getCode())).thenReturn(Optional.of(persona));
        when(aiFeignClient.startInterviewSession(any())).thenReturn(InterviewStartAiResponse.builder()
                .status("success").firstQuestion("Question from the shared interview model").build());
        var result = service.startSession(StartInterviewSessionRequest.builder().personaCode(persona.getCode()).interviewMode(mode)
                .targetRole("Backend").seniorityLevel(SeniorityLevel.SENIOR).cvMarkdown("Original CV").jobDescription("Original JD").build());
        assertEquals(mode, result.getInterviewMode()); assertEquals(1, result.getMessages().size());
        assertEquals("Question from the shared interview model", result.getMessages().getFirst().getContent());
        var payload = ArgumentCaptor.forClass(com.luyenladau.common.dto.request.ai.InterviewStartAiRequest.class);
        verify(aiFeignClient).startInterviewSession(payload.capture());
        assertEquals("Original CV", payload.getValue().getCvSummary()); assertEquals("Original JD", payload.getValue().getJobDescription());
        assertEquals("senior", payload.getValue().getSeniorityLevel());
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"chat", "voice"})
    void chatAndVoiceUseSameDurableTurnContextStreamingAndRetry(String mode) {
        session.setInterviewMode(mode); session.setCvMarkdown("Original CV"); session.setJobDescription("Original JD");
        var request = turn();
        when(streams.stream(any(), any())).thenAnswer(invocation -> {
            assertTrue(messages.stream().anyMatch(message -> message.getSender() == MessageSender.USER && request.getCandidateAnswer().equals(message.getContent())));
            return "Question from shared streaming pipeline";
        });
        var first = service.streamTurn(id, request, owner, event -> {});
        var repeated = service.streamTurn(id, request, owner, event -> {});
        assertEquals(first.getId(), repeated.getId());
        var payload = ArgumentCaptor.forClass(com.luyenladau.common.dto.request.ai.InterviewTurnAiRequest.class);
        verify(streams).stream(payload.capture(), any());
        assertEquals(List.of("Original CV"), payload.getValue().getContextDocuments());
        assertEquals("Original JD", payload.getValue().getJobDescription());
        assertEquals("senior", payload.getValue().getSeniorityLevel());
        assertEquals(request.getCandidateAnswer(), payload.getValue().getCandidateAnswer());
        assertTrue(payload.getValue().getHistory().stream().anyMatch(message -> message.getContent().equals("How do database indexes work?")));
    }

    @Test void retryCreatesIndependentAttemptWithOriginalContextAndFreshAiQuestion() {
        session.setStatus(SessionStatus.COMPLETED);
        session.setEndedAt(Instant.now());
        session.setCvMarkdown("Original private CV");
        session.setJobDescription("Original JD and focus");
        session.setLanguage("en"); session.setStrictMode(true);
        when(aiFeignClient.startInterviewSession(any())).thenReturn(InterviewStartAiResponse.builder()
                .status("success").firstQuestion("How would you design a cache?").build());
        UUID request = UUID.randomUUID();
        var result = service.retrySession(id, request);
        assertNotEquals(id, result.getSessionId());
        assertEquals(id, result.getRetryOfSessionId());
        assertEquals(SessionStatus.IN_PROGRESS, result.getStatus());
        assertEquals(SessionStatus.COMPLETED, session.getStatus());
        assertEquals(1, result.getMessages().size());
        assertEquals("How would you design a cache?", result.getMessages().get(0).getContent());
        var captor = ArgumentCaptor.forClass(InterviewSession.class);
        verify(sessionRepository).save(captor.capture());
        assertEquals("Original private CV", captor.getValue().getCvMarkdown());
        assertEquals(session.getJobDescription(), captor.getValue().getJobDescription());
        assertEquals("en", result.getLanguage()); assertTrue(result.getStrictMode());
        var payload = ArgumentCaptor.forClass(com.luyenladau.common.dto.request.ai.InterviewStartAiRequest.class);
        verify(aiFeignClient).startInterviewSession(payload.capture());
        assertEquals(List.of("How do database indexes work?"), payload.getValue().getPreviousQuestions());
        assertEquals("senior", payload.getValue().getSeniorityLevel());
        verifyNoInteractions(feedbackRepository);
        assertEquals("How do database indexes work?", messages.get(0).getContent());
    }

    @Test void retryIsIdempotentAndCannotTargetForeignOrRunningSession() {
        UUID request = UUID.randomUUID();
        assertThrows(AppException.class, () -> service.retrySession(id, request));
        assertThrows(AppException.class, () -> service.retrySession(UUID.randomUUID(), request));
        var retry = InterviewSession.builder().id(UUID.randomUUID()).userId(owner).persona(persona)
                .retryOfSessionId(id).startRequestId(request).build();
        when(sessionRepository.findByStartRequestIdAndUserId(request, owner)).thenReturn(Optional.of(retry));
        assertEquals(retry.getId(), service.retrySession(id, request).getSessionId());
        retry.setRetryOfSessionId(UUID.randomUUID());
        assertThrows(AppException.class, () -> service.retrySession(id, request));
        verifyNoInteractions(aiFeignClient, feedbackRepository);
        verify(sessionRepository, never()).save(any());
    }

    @Test void retryAiFailurePreservesCompletedSourceAndFeedback() {
        session.setStatus(SessionStatus.COMPLETED);
        when(aiFeignClient.startInterviewSession(any())).thenThrow(new RuntimeException("offline"));
        assertThrows(AppException.class, () -> service.retrySession(id, UUID.randomUUID()));
        assertEquals(SessionStatus.COMPLETED, session.getStatus());
        verify(sessionRepository, never()).save(any()); verifyNoInteractions(feedbackRepository);
        assertEquals(1, messages.size());
    }

    @Test void attemptsValidatePaginationAndScopeItToCurrentOwner() {
        when(sessionRepository.findAttempts(eq(owner), any())).thenReturn(org.springframework.data.domain.Page.empty());
        service.getAttempts(2, 12);
        verify(sessionRepository).findAttempts(owner, org.springframework.data.domain.PageRequest.of(2, 12));
        assertThrows(AppException.class, () -> service.getAttempts(-1, 12));
        assertThrows(AppException.class, () -> service.getAttempts(0, 49));
        assertThrows(AppException.class, () -> service.getAttempts(0, 0));
    }

    private com.luyenladau.common.dto.resposne.interview.InterviewAttemptResponse historyAttempt(UUID id, UUID parent, long time) {
        return new com.luyenladau.common.dto.resposne.interview.InterviewAttemptResponse(id, parent, "Engineer", SeniorityLevel.SENIOR,
                "Tech Lead", 15, "vi", false, SessionStatus.COMPLETED, Instant.ofEpochSecond(time), null, BigDecimal.ZERO);
    }

    @Test void groupsNestedAndBranchedRetriesBeforePaginationUnderTheActualOriginal() {
        UUID root = UUID.randomUUID(), other = UUID.randomUUID(), first = UUID.randomUUID(), second = UUID.randomUUID(), branch = UUID.randomUUID();
        var original = historyAttempt(root, null, 1);
        var child = historyAttempt(first, root, 4);
        var grandchild = historyAttempt(second, first, 6);
        var sibling = historyAttempt(branch, root, 5);
        when(sessionRepository.findAttempts(eq(owner), any())).thenReturn(new org.springframework.data.domain.PageImpl<>(
                List.of(grandchild, sibling, child, historyAttempt(other, null, 2), original)));
        var page = service.getAttemptGroups(0, 1);
        assertEquals(2, page.getTotalElements()); assertEquals(2, page.getTotalPages());
        var group = page.getContent().getFirst();
        assertEquals(original, group.original()); assertEquals(BigDecimal.ZERO, group.original().overallScore());
        assertEquals(List.of(child, sibling, grandchild), group.retries());
        assertEquals(Instant.ofEpochSecond(6), group.lastPracticedAt());
        assertEquals(other, service.getAttemptGroups(1, 1).getContent().getFirst().original().sessionId());
        var empty = service.getAttemptGroups(2, 1);
        assertTrue(empty.isEmpty()); assertEquals(2, empty.getTotalElements());
        verify(sessionRepository, times(3)).findAttempts(owner, org.springframework.data.domain.Pageable.unpaged());
        verifyNoInteractions(messageRepository, feedbackRepository, aiFeignClient, streams);
    }

    @Test void missingOrForeignAncestorsDoNotHideOwnedHistoryOrMergeIndependentSessionsWithTheSameRole() {
        UUID missing = UUID.randomUUID(), child = UUID.randomUUID(), grandchild = UUID.randomUUID(), separate = UUID.randomUUID();
        var visible = historyAttempt(child, missing, 1);
        var retry = historyAttempt(grandchild, child, 3);
        when(sessionRepository.findAttempts(eq(owner), any())).thenReturn(new org.springframework.data.domain.PageImpl<>(
                List.of(retry, historyAttempt(separate, null, 2), visible)));
        var page = service.getAttemptGroups(0, 12);
        assertEquals(2, page.getTotalElements());
        assertEquals(visible, page.getContent().getFirst().original());
        assertEquals(List.of(retry), page.getContent().getFirst().retries());
        assertEquals(separate, page.getContent().getLast().original().sessionId());
        verify(sessionRepository).findAttempts(owner, org.springframework.data.domain.Pageable.unpaged());
        verify(sessionRepository, never()).findById(any());
        verifyNoInteractions(messageRepository, feedbackRepository);
    }

    @Test void corruptLegacyCyclesHaveAStableRootAndDoNotHangOrDuplicateHistory() {
        UUID a = new UUID(0, 1), b = new UUID(0, 2), c = new UUID(0, 3);
        when(sessionRepository.findAttempts(eq(owner), any())).thenReturn(new org.springframework.data.domain.PageImpl<>(
                List.of(historyAttempt(c, a, 3), historyAttempt(b, a, 2), historyAttempt(a, b, 1))));
        var result = service.getAttemptGroups(0, 12);
        assertEquals(1, result.getTotalElements());
        assertEquals(a, result.getContent().getFirst().original().sessionId());
        assertEquals(List.of(b, c), result.getContent().getFirst().retries().stream().map(attempt -> attempt.sessionId()).toList());
    }

    @Test void groupedHistoryValidatesPaginationAndPreservesAnEmptyHistory() {
        assertThrows(AppException.class, () -> service.getAttemptGroups(-1, 12));
        assertThrows(AppException.class, () -> service.getAttemptGroups(0, 0));
        assertThrows(AppException.class, () -> service.getAttemptGroups(0, 49));
        verifyNoInteractions(sessionRepository);
        when(sessionRepository.findAttempts(eq(owner), any())).thenReturn(org.springframework.data.domain.Page.empty());
        assertEquals(0, service.getAttemptGroups(0, 12).getTotalElements());
    }

    @Test void answerIsDurableBeforeAiRunsAndRetryIsIdempotent() {
        var request = turn();
        when(aiFeignClient.processInterviewTurn(any())).thenAnswer(i -> {
            assertTrue(messages.stream().anyMatch(m -> request.getClientTurnId().equals(m.getClientTurnId()) && m.getSender() == MessageSender.USER));
            assertEquals(request.getClientTurnId(), session.getPendingTurnId());
            return InterviewTurnAiResponse.builder().status("success").interviewerReply("When is an index not helpful?").build();
        });
        var first = service.submitTurn(id, request);
        var replay = service.submitTurn(id, request);
        assertEquals(first.getId(), replay.getId());
        assertNull(session.getPendingTurnId());
        verify(aiFeignClient, times(1)).processInterviewTurn(any());
        assertEquals(3, messages.size());
    }

    @Test void aiFailureKeepsAnswerAndDoesNotInventReply() {
        when(aiFeignClient.processInterviewTurn(any())).thenThrow(new RuntimeException("offline"));
        assertThrows(AppException.class, () -> service.submitTurn(id, turn()));
        assertEquals(2, messages.size());
        assertEquals(MessageSender.USER, messages.get(1).getSender());
        assertEquals("INTERRUPTED", messages.get(1).getDeliveryStatus());
        assertNull(session.getPendingTurnId());
    }

    @Test void sessionIdSeniorityCvAndPhaseAreOwnedServerData() {
        session.setCvMarkdown("Private CV");
        session.setStartedAt(Instant.now().minusSeconds(14 * 60));
        when(aiFeignClient.processInterviewTurn(any())).thenReturn(InterviewTurnAiResponse.builder().status("success").interviewerReply("Final question?").build());
        service.submitTurn(id, turn());
        var captor = ArgumentCaptor.forClass(com.luyenladau.common.dto.request.ai.InterviewTurnAiRequest.class);
        verify(aiFeignClient).processInterviewTurn(captor.capture());
        assertEquals(id.toString(), captor.getValue().getSessionId());
        assertEquals("senior", captor.getValue().getSeniorityLevel());
        assertEquals(List.of("Private CV"), captor.getValue().getContextDocuments());
        assertEquals("last_question", captor.getValue().getPhase());
        assertTrue(session.getLastQuestionAsked());
    }

    @Test void cancelledQueuedTurnCannotStartLater() {
        var request = turn();
        service.cancelTurn(id, request.getClientTurnId(), owner);
        assertThrows(AppException.class, () -> service.submitTurn(id, request));
        verifyNoInteractions(aiFeignClient);
    }

    @Test void expiredSessionCannotAcceptMoreAnswers() {
        session.setStartedAt(Instant.now().minusSeconds(10000));
        assertThrows(AppException.class, () -> service.submitTurn(id, turn()));
        verifyNoInteractions(aiFeignClient);
    }

    @Test void finishRejectsUnansweredAndPendingSessions() {
        assertThrows(AppException.class, () -> service.finishSession(id));
        session.setPendingTurnId(UUID.randomUUID());
        assertThrows(AppException.class, () -> service.finishSession(id));
        verify(feedbackRepository, never()).save(any());
        verifyNoInteractions(aiFeignClient);
    }

    @Test void gradingFailureDoesNotPersistFallbackOrCompleteSession() {
        messages.add(SessionMessage.builder().session(session).sender(MessageSender.USER).content("An actual candidate answer.").turnIndex(1).build());
        when(aiFeignClient.finalizeInterviewFeedback(any())).thenThrow(new RuntimeException("offline"));
        assertThrows(AppException.class, () -> service.finishSession(id));
        assertEquals(SessionStatus.IN_PROGRESS, session.getStatus());
        verify(feedbackRepository, never()).save(any());
    }

    @Test void successfulGradeIsPersistedBeforeCompletion() {
        messages.add(SessionMessage.builder().session(session).sender(MessageSender.USER).content("An actual candidate answer.").turnIndex(1).build());
        when(aiFeignClient.finalizeInterviewFeedback(any())).thenReturn(InterviewFinalizeAiResponse.builder().status("success")
                .data(InterviewFinalizeAiResponse.FinalizeData.builder().overallScore(BigDecimal.valueOf(82)).overallRating("Good")
                        .technicalScore(BigDecimal.valueOf(80)).communicationScore(BigDecimal.valueOf(84)).problemSolvingScore(BigDecimal.valueOf(81))
                        .systemDesignScore(BigDecimal.valueOf(82)).confidenceScore(BigDecimal.valueOf(83)).cultureFitScore(BigDecimal.valueOf(82)).build()).build());
        when(feedbackRepository.save(any())).thenAnswer(i -> { SessionFeedback f = i.getArgument(0); f.setId(UUID.randomUUID()); return f; });
        var result = service.finishSession(id, "{\"monitoring_available\":false}");
        assertEquals(BigDecimal.valueOf(82), result.getOverallScore());
        assertEquals("GIỎI", result.getOverallRating());
        assertEquals("{\"monitoring_available\":false}", result.getIntegrityReportJson());
        assertEquals(SessionStatus.COMPLETED, session.getStatus());
    }

    @Test void guestCanFinishSaveAndReloadFeedbackWithoutAnAccount() {
        UUID guest = UUID.randomUUID();
        session.setUserId(null); session.setGuestId(guest);
        when(sessionRepository.findGuestOwnedForUpdate(id, guest)).thenReturn(Optional.of(session));
        when(sessionRepository.findByIdAndGuestId(id, guest)).thenReturn(Optional.of(session));
        messages.add(SessionMessage.builder().session(session).sender(MessageSender.USER).content("My trial interview answer.").turnIndex(1).build());
        when(aiFeignClient.finalizeInterviewFeedback(any())).thenReturn(InterviewFinalizeAiResponse.builder().status("success")
                .data(InterviewFinalizeAiResponse.FinalizeData.builder().overallScore(BigDecimal.valueOf(82))
                        .technicalScore(BigDecimal.valueOf(80)).communicationScore(BigDecimal.valueOf(84)).problemSolvingScore(BigDecimal.valueOf(81))
                        .systemDesignScore(BigDecimal.valueOf(82)).confidenceScore(BigDecimal.valueOf(83)).cultureFitScore(BigDecimal.valueOf(82)).build()).build());
        var stored = new java.util.concurrent.atomic.AtomicReference<SessionFeedback>();
        when(feedbackRepository.findBySessionId(id)).thenAnswer(i -> Optional.ofNullable(stored.get()));
        when(feedbackRepository.save(any())).thenAnswer(i -> {
            SessionFeedback saved = i.getArgument(0); saved.setId(UUID.randomUUID()); stored.set(saved); return saved;
        });
        var result = service.finishTrialSession(id, guest);
        assertEquals(SessionStatus.COMPLETED, session.getStatus());
        assertNull(session.getUserId()); assertEquals(guest, session.getGuestId());
        assertEquals(result.getFeedbackId(), service.getTrialSessionFeedback(id, guest).getFeedbackId());
        assertEquals(result.getFeedbackId(), service.finishTrialSession(id, guest).getFeedbackId());
        verify(aiFeignClient, times(1)).finalizeInterviewFeedback(any());
        verifyNoInteractions(currentUser);
    }

    @Test void strictGradeDeductsRecordedCameraPointsAndPersistsReconciliation() throws Exception {
        session.setStrictMode(true);
        messages.add(SessionMessage.builder().session(session).sender(MessageSender.USER).content("An actual candidate answer.").turnIndex(1).build());
        when(aiFeignClient.finalizeInterviewFeedback(any())).thenReturn(InterviewFinalizeAiResponse.builder().status("success")
                .data(InterviewFinalizeAiResponse.FinalizeData.builder().overallScore(BigDecimal.valueOf(82)).overallRating("Good")
                        .technicalScore(BigDecimal.valueOf(80)).communicationScore(BigDecimal.valueOf(84)).problemSolvingScore(BigDecimal.valueOf(81))
                        .systemDesignScore(BigDecimal.valueOf(82)).confidenceScore(BigDecimal.valueOf(83)).cultureFitScore(BigDecimal.valueOf(82)).build()).build());
        when(feedbackRepository.save(any())).thenAnswer(i -> { SessionFeedback f = i.getArgument(0); f.setId(UUID.randomUUID()); return f; });
        var result = service.finishSession(id, "{\"monitoring_available\":true,\"final_integrity_score\":70,\"deductions_breakdown\":{\"occlusion\":30}}");
        assertEquals(0, BigDecimal.valueOf(52).compareTo(result.getOverallScore()));
        assertEquals("YẾU", result.getOverallRating());
        var scoring = new com.fasterxml.jackson.databind.ObjectMapper().readTree(result.getIntegrityReportJson()).path("score_breakdown");
        assertEquals(82, scoring.path("content_score").asInt());
        assertEquals(30, scoring.path("camera_deduction").asInt());
        assertEquals(52, scoring.path("final_score").asInt());
    }
}
