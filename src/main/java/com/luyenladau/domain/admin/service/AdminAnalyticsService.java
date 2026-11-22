package com.luyenladau.domain.admin.service;

import com.luyenladau.common.exception.AppException;
import com.luyenladau.common.exception.ErrorCode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;

@Service
public class AdminAnalyticsService {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final JdbcTemplate jdbc;
    private final Clock clock;

    @Autowired
    public AdminAnalyticsService(JdbcTemplate jdbc) { this(jdbc, Clock.systemUTC()); }
    public AdminAnalyticsService(JdbcTemplate jdbc, Clock clock) { this.jdbc = jdbc; this.clock = clock; }

    public record Activity(LocalDate date, long newUsers, long cvEvaluations, long interviews, long submissions) {}
    public record Totals(long newUsers, long cvEvaluations, long interviews, long submissions) {}
    public record Content(long published, long draft, long archived) {}
    public record Interviews(long completed, long inProgress, long abandoned, long chat, long voice) {}
    public record Analytics(int days, String timezone, LocalDate startDate, LocalDate endDate, Instant generatedAt,
                            List<Activity> activity, Totals previousPeriod, Content problems, Content questions, Interviews interviews) {}

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Analytics analytics(int days) {
        if (days != 7 && days != 30 && days != 90) throw new AppException(ErrorCode.INVALID_REQUEST);
        Instant now = clock.instant();
        LocalDate end = now.atZone(ZONE).toLocalDate(), start = end.minusDays(days - 1L), previousStart = start.minusDays(days);
        var users = daily("users", "created_at", false, previousStart, now);
        var cvs = daily("cv_evaluations", "created_at", true, previousStart, now);
        var sessions = daily("interview_sessions", "started_at", true, previousStart, now);
        var submissions = daily("submissions", "created_at", false, previousStart, now);
        var activity = start.datesUntil(end.plusDays(1)).map(day -> new Activity(day, users.getOrDefault(day, 0L),
                cvs.getOrDefault(day, 0L), sessions.getOrDefault(day, 0L), submissions.getOrDefault(day, 0L))).toList();
        var previous = new Totals(sumBefore(users, start), sumBefore(cvs, start), sumBefore(sessions, start), sumBefore(submissions, start));
        var interviews = jdbc.queryForObject("""
                select count(*) filter (where status = 'COMPLETED'), count(*) filter (where status = 'IN_PROGRESS'),
                       count(*) filter (where status = 'ABANDONED'), count(*) filter (where interview_mode = 'chat'),
                       count(*) filter (where interview_mode = 'voice') from interview_sessions
                """, (row, index) -> new Interviews(row.getLong(1), row.getLong(2), row.getLong(3), row.getLong(4), row.getLong(5)));
        return new Analytics(days, ZONE.getId(), start, end, now, activity, previous, content("problems"), content("question_bank"), interviews);
    }

    private Map<LocalDate, Long> daily(String table, String column, boolean instant, LocalDate start, Instant now) {
        // Table/column names come only from the fixed calls above. Instant columns
        // use the business timezone; LocalDateTime columns retain their stored date.
        String date = instant ? "cast(" + column + " at time zone 'Asia/Ho_Chi_Minh' as date)" : "cast(" + column + " as date)";
        Object lower = instant ? start.atStartOfDay(ZONE).toOffsetDateTime() : start.atStartOfDay();
        Object upper = instant ? now.atOffset(ZoneOffset.UTC) : LocalDateTime.ofInstant(now, ZONE);
        Map<LocalDate, Long> counts = new HashMap<>();
        jdbc.query("select " + date + " as day, count(*) as total from " + table + " where " + column
                        + " >= ? and " + column + " <= ? group by 1", row -> {
            counts.put(row.getDate("day").toLocalDate(), row.getLong("total"));
        }, lower, upper);
        return counts;
    }
    private long sumBefore(Map<LocalDate, Long> counts, LocalDate start) {
        return counts.entrySet().stream().filter(entry -> entry.getKey().isBefore(start)).mapToLong(Map.Entry::getValue).sum();
    }
    private Content content(String table) {
        return jdbc.queryForObject("select count(*) filter (where status = 'PUBLISHED'), count(*) filter (where status = 'DRAFT'), "
                + "count(*) filter (where status = 'ARCHIVED') from " + table + (table.equals("problems") ? " where deleted_at IS NULL" : ""),
                (row, index) -> new Content(row.getLong(1), row.getLong(2), row.getLong(3)));
    }
}
