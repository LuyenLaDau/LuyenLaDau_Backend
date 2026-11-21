package com.luyenladau.domain.admin;

import com.luyenladau.common.exception.AppException;
import com.luyenladau.common.exception.ErrorCode;
import com.luyenladau.domain.admin.service.AdminAnalyticsService;
import com.luyenladau.support.PostgresFixture;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.time.*;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(named = "admin.pg.url", matches = ".+")
class AdminAnalyticsPostgresTest {
    private Connection connection;
    private Statement sql;
    private AdminAnalyticsService service;

    @BeforeEach void prepare() throws Exception {
        connection = PostgresFixture.root(); sql = connection.createStatement();
        try (var marker = sql.executeQuery("select current_setting('lld.disposable', true)")) {
            assertTrue(marker.next()); assertEquals("admin-review", marker.getString(1));
        }
        String schema = "analytics_" + UUID.randomUUID().toString().replace("-", "");
        sql.execute("create schema " + schema); connection.setSchema(schema);
        sql.execute("create table users(created_at timestamp)");
        sql.execute("create table cv_evaluations(created_at timestamptz)");
        sql.execute("create table interview_sessions(started_at timestamptz, status varchar(20), interview_mode varchar(20))");
        sql.execute("create table submissions(created_at timestamp)");
        sql.execute("create table problems(status varchar(20), deleted_at timestamp)"); sql.execute("create table question_bank(status varchar(20))");
        service = new AdminAnalyticsService(new JdbcTemplate(new SingleConnectionDataSource(connection, true)),
                Clock.fixed(Instant.parse("2026-11-20T05:00:00Z"), ZoneOffset.UTC));
    }
    @AfterEach void close() throws Exception { if (sql != null) sql.close(); if (connection != null) connection.close(); }

    @ParameterizedTest @ValueSource(ints={7,30,90}) void emptyDatabaseHasEveryCalendarDayAndZeroCounts(int days) {
        var result = service.analytics(days);
        assertEquals(days, result.activity().size()); assertEquals(LocalDate.of(2026,11,20), result.endDate());
        assertEquals(result.endDate().minusDays(days - 1L), result.activity().getFirst().date());
        assertTrue(result.activity().stream().allMatch(day -> day.newUsers() + day.cvEvaluations() + day.interviews() + day.submissions() == 0));
        assertEquals(0, result.previousPeriod().newUsers()); assertEquals(0, result.interviews().completed());
        assertEquals("Asia/Ho_Chi_Minh", result.timezone());
    }
    @Test void instantDatesUseVietnamMidnightRegardlessOfDatabaseTimezone() throws Exception {
        sql.execute("insert into cv_evaluations values ('2026-11-19 16:59:59+00'),('2026-11-19 17:00:00+00')");
        sql.execute("insert into interview_sessions values ('2026-11-19 17:00:00+00','COMPLETED','voice')");
        sql.execute("insert into users values ('2026-11-20 00:00:00')");
        sql.execute("insert into submissions values ('2026-11-19 23:59:59')");
        var first = service.analytics(7);
        var today = first.activity().getLast(); var yesterday = first.activity().get(5);
        assertEquals(1, today.cvEvaluations()); assertEquals(1, yesterday.cvEvaluations());
        assertEquals(1, today.interviews()); assertEquals(1, today.newUsers()); assertEquals(1, yesterday.submissions());
        sql.execute("set time zone 'America/New_York'");
        assertEquals(first.activity(), service.analytics(7).activity());
    }
    @Test void previousPeriodBoundsAreExactAndFutureEventsAreExcluded() throws Exception {
        sql.execute("insert into users values ('2026-11-06 23:59:59'),('2026-11-07 00:00:00'),('2026-11-13 23:59:59'),('2026-11-14 00:00:00'),('2026-11-20 12:00:01')");
        sql.execute("insert into cv_evaluations values ('2026-11-06 17:00:00+00'),('2026-11-13 17:00:00+00'),('2026-11-20 05:00:01+00')");
        var result = service.analytics(7);
        assertEquals(2, result.previousPeriod().newUsers()); assertEquals(1, result.previousPeriod().cvEvaluations());
        assertEquals(1, result.activity().stream().mapToLong(AdminAnalyticsService.Activity::newUsers).sum());
        assertEquals(1, result.activity().stream().mapToLong(AdminAnalyticsService.Activity::cvEvaluations).sum());
    }
    @Test void contentAndInterviewBreakdownsCountAllStatusesAndModesFromRealRows() throws Exception {
        sql.execute("insert into problems(status) values ('PUBLISHED'),('PUBLISHED'),('DRAFT'),('ARCHIVED')");
        sql.execute("insert into question_bank values ('DRAFT'),('DRAFT'),('PUBLISHED')");
        sql.execute("insert into interview_sessions values ('2026-10-01+07','COMPLETED','chat'),('2026-11-19+07','IN_PROGRESS','voice'),('2026-11-19+07','ABANDONED',null)");
        var result = service.analytics(7);
        assertEquals(new AdminAnalyticsService.Content(2,1,1), result.problems());
        assertEquals(new AdminAnalyticsService.Content(1,2,0), result.questions());
        assertEquals(new AdminAnalyticsService.Interviews(1,1,1,1,1), result.interviews());
    }
    @Test void unsupportedRangesAreRejected() {
        for (int days : new int[]{-1,0,14,1000000}) {
            assertEquals(ErrorCode.INVALID_REQUEST, assertThrows(AppException.class, () -> service.analytics(days)).getErrorCode());
        }
    }
}
