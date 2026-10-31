package com.luyenladau.domain.interview.controller;

import com.luyenladau.common.dto.resposne.ApiResponse;
import com.luyenladau.common.enums.Verdict;
import com.luyenladau.domain.auth.service.CurrentUserService;
import com.luyenladau.domain.interview.repository.*;
import com.luyenladau.domain.interview.entity.SessionFeedback;
import com.luyenladau.domain.interview.enums.SessionStatus;
import com.luyenladau.domain.evaluation.repository.CvEvaluationRepository;
import com.luyenladau.domain.codeexecution.repository.SubmissionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.*;
import java.util.function.Function;

@RestController
@RequiredArgsConstructor
@RequestMapping("/dashboard")
public class DashboardController {
    private final CurrentUserService currentUser;
    private final InterviewSessionRepository sessions;
    private final SessionFeedbackRepository feedbacks;
    private final CvEvaluationRepository cvs;
    private final SubmissionRepository submissions;

    public record RecentSession(UUID sessionId, String targetRole, String personaName, String status,
                                Instant startedAt, Double score, long durationSeconds) {}
    public record Day(String date, long sessions, Double averageScore) {}
    public record Skill(String name, Double score) {}
    public record Overview(long interviewSessions, long completedInterviews, long cvEvaluations, long codeSubmissions,
                           long acceptedSubmissions, long interviewMinutes, Double averageInterviewScore, Double averageCvScore,
                           UUID activeSessionId, List<RecentSession> recentSessions, List<Day> weeklyProgress, List<Skill> skills) {}

    @GetMapping("/overview")
    @Transactional(readOnly = true)
    public ApiResponse<Overview> overview() {
        Long owner = currentUser.requireId();
        var ownedSessions = sessions.findByUserIdOrderByStartedAtDesc(owner);
        var ownedFeedback = feedbacks.findBySessionUserIdOrderByCreatedAtDesc(owner);
        var cvHistory = cvs.findHistory(owner);
        Map<UUID, Double> scores = new HashMap<>();
        for (var feedback : ownedFeedback) if (feedback.getOverallScore() != null) {
            scores.put(feedback.getSession().getId(), feedback.getOverallScore().doubleValue());
        }
        var recent = ownedSessions.stream().limit(20).map(s -> new RecentSession(s.getId(), s.getTargetRole(),
                s.getPersona().getName(), s.getStatus().name(), s.getStartedAt(), scores.get(s.getId()),
                Math.max(0, Duration.between(s.getStartedAt(), s.getEndedAt() != null ? s.getEndedAt()
                        : Instant.now().isBefore(s.deadline()) ? Instant.now() : s.deadline()).getSeconds()))).toList();
        long minutes = ownedSessions.stream().mapToLong(s -> Math.max(0, Duration.between(s.getStartedAt(),
                s.getEndedAt() != null ? s.getEndedAt() : Instant.now().isBefore(s.deadline()) ? Instant.now() : s.deadline()).toSeconds())).sum() / 60;
        UUID active = ownedSessions.stream().filter(s -> s.getStatus() == SessionStatus.IN_PROGRESS && Instant.now().isBefore(s.deadline()))
                .map(s -> s.getId()).findFirst().orElse(null);
        ZoneId zone = ZoneId.of("Asia/Ho_Chi_Minh");
        LocalDate today = LocalDate.now(zone);
        List<Day> days = new ArrayList<>();
        for (int ago = 6; ago >= 0; ago--) {
            LocalDate date = today.minusDays(ago);
            var dayScores = ownedFeedback.stream().filter(f -> f.getCreatedAt().atZone(zone).toLocalDate().equals(date))
                    .map(f -> f.getOverallScore() == null ? null : f.getOverallScore().doubleValue()).filter(Objects::nonNull).toList();
            days.add(new Day(date.toString(), dayScores.size(), average(dayScores)));
        }
        var skills = List.of(skill("Kỹ thuật", ownedFeedback, SessionFeedback::getTechnicalScore),
                skill("Giao tiếp", ownedFeedback, SessionFeedback::getCommunicationScore),
                skill("Thiết kế hệ thống", ownedFeedback, SessionFeedback::getSystemDesignScore),
                skill("Giải quyết vấn đề", ownedFeedback, SessionFeedback::getProblemSolvingScore),
                skill("Tự tin", ownedFeedback, SessionFeedback::getConfidenceScore),
                skill("Văn hóa", ownedFeedback, SessionFeedback::getCultureFitScore));
        return ApiResponse.<Overview>builder().result(new Overview(ownedSessions.size(), ownedFeedback.size(), cvHistory.size(),
                submissions.countByUserIdAndVerdictIsNotNull(owner), submissions.countByUserIdAndVerdict(owner, Verdict.ACCEPTED),
                minutes, average(new ArrayList<>(scores.values())), average(cvHistory.stream().map(c -> c.getTotalScore()).filter(Objects::nonNull).toList()),
                active, recent, days, skills)).build();
    }

    private Skill skill(String name, List<SessionFeedback> feedback, Function<SessionFeedback, java.math.BigDecimal> getter) {
        return new Skill(name, average(feedback.stream().map(getter).filter(Objects::nonNull).map(java.math.BigDecimal::doubleValue).toList()));
    }
    private Double average(List<Double> values) {
        return values.isEmpty() ? null : Math.round(values.stream().mapToDouble(Double::doubleValue).average().orElseThrow() * 10) / 10.0;
    }
}
