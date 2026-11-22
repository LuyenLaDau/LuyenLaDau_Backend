package com.luyenladau.domain.codeexecution;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.luyenladau.common.dto.request.codeexecution.*;
import com.luyenladau.common.enums.*;
import com.luyenladau.common.exception.AppException;
import com.luyenladau.domain.admin.service.AdminAuditService;
import com.luyenladau.domain.codeexecution.config.ExecutionLimits;
import com.luyenladau.domain.codeexecution.entity.*;
import com.luyenladau.domain.codeexecution.repository.*;
import com.luyenladau.domain.codeexecution.service.*;
import com.luyenladau.support.PostgresFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.*;
import org.springframework.transaction.annotation.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(named="admin.pg.url", matches=".+")
@DataJpaTest(properties={"spring.jpa.show-sql=false", "logging.level.root=WARN"})
@AutoConfigureTestDatabase(replace=AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes=ProblemCatalogPostgresTest.Config.class)
class ProblemCatalogPostgresTest {
    @Configuration @EntityScan("com.luyenladau.domain")
    @EnableJpaRepositories("com.luyenladau.domain.codeexecution.repository")
    @Import({AdminProblemService.class, ProblemService.class, ProblemAcceptanceService.class})
    static class Config {
        @Bean ObjectMapper json() { return new ObjectMapper().findAndRegisterModules(); }
        @Bean ExecutionLimits limits() { return new ExecutionLimits("judge0",60,60); }
    }
    @DynamicPropertySource static void postgres(DynamicPropertyRegistry registry) { PostgresFixture.configure(registry); }
    @MockBean AdminAuditService audit;
    @Autowired AdminProblemService admin;
    @Autowired ProblemService catalog;
    @Autowired ProblemRepository problems;
    @Autowired SubmissionRepository submissions;

    private CreateProblemRequest request() {
        return CreateProblemRequest.builder().title("catalog-"+UUID.randomUUID()).code("manual-code")
                .difficulty("EASY").category("Array").description("Print the input.").acceptedRate("99%")
                .timeLimitDisplay("30 mins").timeLimitSeconds(10)
                .languages(Map.of("python",CreateProblemRequest.LanguageItem.builder().label("Python")
                        .filename("solution.py").monacoLanguage("python").code("print(input())").build()))
                .testCases(List.of(CreateProblemRequest.TestCaseItem.builder().input("1").expectedOutput("1").build())).build();
    }
    private void submit(long id, Verdict verdict, SubmissionStatus status) {
        submissions.saveAndFlush(Submission.builder().problemId(id).userId(20L).language(SupportedLanguage.PYTHON)
                .code("print(1)").verdict(verdict).status(status).build());
    }

    @Test void generatedMetadataAndDeletionWorkAcrossAdminPublicAndHistoricalViews() {
        var created=admin.createProblem(request());
        assertTrue(created.getCode().matches("BT[0-9]{6,8}"));
        assertNull(created.getAcceptedRate()); assertEquals("10 giây",created.getTimeLimitDisplay());
        var published=admin.setStatus(created.getId(),ContentStatus.PUBLISHED,created.getVersion());
        submit(created.getId(),Verdict.ACCEPTED,SubmissionStatus.SUCCESS);
        submit(created.getId(),Verdict.WRONG_ANSWER,SubmissionStatus.SUCCESS);
        submit(created.getId(),Verdict.COMPILE_ERROR,SubmissionStatus.COMPILE_ERROR);
        submit(created.getId(),Verdict.SYSTEM_ERROR,SubmissionStatus.ERROR);
        submit(created.getId(),null,SubmissionStatus.SUCCESS); // A sandbox run.
        submit(created.getId(),Verdict.ACCEPTED,SubmissionStatus.RUNNING);
        var updated=admin.updateProblem(created.getId(),UpdateProblemRequest.builder().code("changed")
                .acceptedRate("100%").timeLimitDisplay("99 hours").build());
        assertEquals(created.getCode(),updated.getCode()); assertEquals("33.3%",updated.getAcceptedRate());
        assertEquals("10 giây",updated.getTimeLimitDisplay());
        assertEquals("33.3%",admin.getProblems(created.getTitle(),null,null,0,12).getContent().getFirst().getAcceptedRate());
        assertEquals("33.3%",catalog.listProblems(null,null,created.getTitle(),PageRequest.of(0,12)).getContent().getFirst().getAcceptedRate());
        long history=submissions.count();
        admin.deleteProblem(created.getId());
        assertNotNull(problems.findById(created.getId()).orElseThrow().getDeletedAt());
        assertEquals(history,submissions.count());
        assertEquals(0,admin.getProblems(created.getTitle(),null,null,0,12).getTotalElements());
        assertEquals(0,catalog.listProblems(null,null,created.getTitle(),PageRequest.of(0,12)).getTotalElements());
        assertThrows(AppException.class,()->admin.getProblemById(created.getId()));
        assertThrows(AppException.class,()->admin.updateProblem(created.getId(),UpdateProblemRequest.builder().title("resurrect").build()));
        assertThrows(AppException.class,()->admin.setStatus(created.getId(),ContentStatus.PUBLISHED,published.getVersion()));
        assertThrows(AppException.class,()->catalog.getProblemEntity(created.getId())); // No new run/submit.
        assertThrows(AppException.class,()->catalog.getProblemDetail(created.getId(),null));
        assertThrows(AppException.class,()->catalog.getProblemDetail(created.getId(),21L));
        assertEquals("ARCHIVED",catalog.getProblemDetail(created.getId(),20L).getStatus());
    }

    @Test @Transactional(propagation=Propagation.NOT_SUPPORTED)
    void parallelCreatesReceiveUniqueCodesWithoutManualInput() throws Exception {
        try(var executor=Executors.newFixedThreadPool(4)) {
            List<Callable<String>> tasks=new ArrayList<>();
            for(int i=0;i<12;i++) tasks.add(()->admin.createProblem(request()).getCode());
            Set<String> codes=new HashSet<>();
            for(var result:executor.invokeAll(tasks)) assertTrue(codes.add(result.get()));
            assertEquals(12,codes.size());
        }
    }

    @Test void migrationAdvancesPastLegacyCodesAndNeverReusesAnAllocatedNumber() throws Exception {
        var migration=new ClassPathResource("db/production/V10__problem_catalog_management.sql").getContentAsString(StandardCharsets.UTF_8);
        try(var connection=PostgresFixture.root(); var sql=connection.createStatement()) {
            String schema="problem_upgrade_"+UUID.randomUUID().toString().replace("-","");
            sql.execute("create schema "+schema);connection.setSchema(schema);
            sql.execute("create table problems(code varchar(10),status varchar(20))");
            sql.execute("insert into problems values('BT009999','DRAFT'),('#001','PUBLISHED')");
            sql.execute(migration);
            try(var row=sql.executeQuery("select nextval('problem_code_seq')")){assertTrue(row.next());assertEquals(10000,row.getLong(1));}
            sql.execute(migration);
            try(var row=sql.executeQuery("select nextval('problem_code_seq')")){assertTrue(row.next());assertEquals(10001,row.getLong(1));}
        }
    }
}
