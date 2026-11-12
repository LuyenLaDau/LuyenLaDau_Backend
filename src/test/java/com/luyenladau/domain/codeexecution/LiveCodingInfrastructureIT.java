package com.luyenladau.domain.codeexecution;

import com.luyenladau.common.dto.request.codeexecution.*;
import com.luyenladau.common.enums.*;
import com.luyenladau.common.exception.*;
import com.luyenladau.domain.codeexecution.config.*;
import com.luyenladau.domain.codeexecution.engine.Judge0ExecutionEngine;
import com.luyenladau.domain.codeexecution.entity.*;
import com.luyenladau.domain.codeexecution.repository.*;
import com.luyenladau.domain.codeexecution.service.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.*;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.*;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;

/** Explicit test against real Judge0; uses an isolated H2 database and fixture code only. */
@SpringBootTest(classes = LiveCodingInfrastructureIT.Config.class, webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {"spring.datasource.url=jdbc:h2:mem:livecoding;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
                "spring.datasource.driver-class-name=org.h2.Driver", "spring.jpa.hibernate.ddl-auto=create-drop",
                "spring.jpa.show-sql=false", "code-execution.engine=judge0", "logging.level.root=WARN"})
@DirtiesContext
class LiveCodingInfrastructureIT {
    @Configuration @EnableAutoConfiguration @EntityScan(basePackageClasses = Problem.class)
    @EnableJpaRepositories(basePackageClasses = ProblemRepository.class)
    @Import({Judge0Config.class, Judge0RestTemplateConfig.class, Judge0ExecutionEngine.class,
            JudgeService.class, ProblemService.class, SubmissionServiceImpl.class})
    static class Config {}

    @DynamicPropertySource static void properties(DynamicPropertyRegistry registry) {
        registry.add("code-execution.judge0.api-url", () -> System.getProperty("it.judge0.url", "http://localhost:2358"));
        registry.add("code-execution.judge0.auth-token", () -> System.getenv("IT_JUDGE0_AUTH_TOKEN"));
    }
    private static final Map<SupportedLanguage, String> PROGRAMS = Map.of(
            SupportedLanguage.PYTHON, "import sys\na,b=map(int,sys.stdin.read().split())\nprint(a+b)",
            SupportedLanguage.JAVASCRIPT, "const fs=require('fs');const [a,b]=fs.readFileSync(0,'utf8').trim().split(/\\s+/).map(Number);console.log(a+b);",
            SupportedLanguage.JAVA, "import java.util.*; public class Main { public static void main(String[] args) { Scanner s=new Scanner(System.in); System.out.println(s.nextInt()+s.nextInt()); }}",
            SupportedLanguage.CPP, "#include <iostream>\nint main(){int a,b;std::cin>>a>>b;std::cout<<a+b;}",
            SupportedLanguage.GO, "package main\nimport \"fmt\"\nfunc main(){var a,b int;fmt.Scan(&a,&b);fmt.Println(a+b)}");
    @Autowired JudgeService judge;
    @Autowired SubmissionService submissions;
    @Autowired ProblemRepository problems;
    @Autowired SubmissionRepository submissionRepository;
    @Autowired TestCaseRepository testCases;
    private Problem problem;

    @BeforeEach void prepare() {
        submissionRepository.deleteAll(); testCases.deleteAll(); problems.deleteAll();
        problem = problems.save(Problem.builder().code("#REAL").title("Sum fixture").category("Array")
                .difficulty(Difficulty.EASY).description("Print the sum of two integers").timeLimitSeconds(1)
                .boilerplateCode("{\"python\":{},\"javascript\":{},\"java\":{},\"cpp\":{},\"go\":{}}")
                .build());
        testCases.save(TestCase.builder().problem(problem).input("2 7\n").expectedOutput("9").isHidden(false).orderIndex(1).build());
        testCases.save(TestCase.builder().problem(problem).input("-3 13\n").expectedOutput("10").isHidden(true).orderIndex(2).build());
    }

    private SubmitCodeRequest request(String source, String language) {
        return SubmitCodeRequest.builder().problemId(problem.getId()).language(language).code(source).build();
    }

    @ParameterizedTest @EnumSource(SupportedLanguage.class)
    void judgesAllLanguagesAndPersistsOnlyRedactedHiddenResults(SupportedLanguage language) {
        var result = judge.submitCode(request(PROGRAMS.get(language), language.getName()), 10L, "127.0.0.1");
        assertThat(result.getVerdict()).isEqualTo("ACCEPTED");
        assertThat(result.getTestsPassed()).isEqualTo(2);
        var saved = submissions.getSubmission(result.getId(), 10L);
        assertThat(saved.getCode()).isEqualTo(PROGRAMS.get(language));
        assertThat(saved.getTestCaseResults().get(1).getInput()).isEqualTo("[Hidden]");
        assertThat(saved.getTestCaseResults().get(1).getActualOutput()).isEqualTo("[Hidden]");
        assertThat(judge.getSubmissionHistory(problem.getId(), 10L)).hasSize(1);
        assertThat(judge.getSubmissionHistory(problem.getId(), 20L)).isEmpty();
        assertThatThrownBy(() -> submissions.getSubmission(result.getId(), 20L))
                .isInstanceOfSatisfying(AppException.class, error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.SUBMISSION_NOT_FOUND));
    }

    @Test void customInputRunsWithoutBeingAddedToJudgedHistory() {
        var result = judge.runCode(RunCodeRequest.builder().problemId(problem.getId()).language("python")
                .code(PROGRAMS.get(SupportedLanguage.PYTHON)).stdin("4 8\n").build(), 10L, "127.0.0.1");
        assertThat(result.getStatus()).isEqualTo(SubmissionStatus.SUCCESS);
        assertThat(result.getStdout().trim()).isEqualTo("12");
        assertThat(judge.getSubmissionHistory(problem.getId(), 10L)).isEmpty();
    }

    @Test void preservesWrongAnswerRuntimeCompileAndTimeoutVerdicts() {
        assertThat(judge.submitCode(request("print(0)", "python"), 10L, "127.0.0.1").getVerdict()).isEqualTo("WRONG_ANSWER");
        var runtime = judge.submitCode(request("raise ValueError(input())", "python"), 10L, "127.0.0.1");
        assertThat(runtime.getVerdict()).isEqualTo("RUNTIME_ERROR");
        assertThat(runtime.getTestCaseResults().get(1).getErrorMessage()).isNull();
        assertThat(judge.submitCode(request("public class Main { syntax error }", "java"), 10L, "127.0.0.1").getVerdict()).isEqualTo("COMPILE_ERROR");
        assertThat(judge.submitCode(request("while True: pass", "python"), 10L, "127.0.0.1").getVerdict()).isEqualTo("TIME_LIMIT_EXCEEDED");
    }

    @Test void archivedProblemRetainsHistoryAndRejectsNewSubmissions() {
        var previous = judge.submitCode(request(PROGRAMS.get(SupportedLanguage.PYTHON), "python"), 10L, "127.0.0.1");
        problem.setStatus(ContentStatus.ARCHIVED); problems.save(problem);
        assertThat(submissions.getSubmission(previous.getId(), 10L).getVerdict()).isEqualTo("ACCEPTED");
        assertThatThrownBy(() -> judge.submitCode(request("pass", "python"), 10L, "127.0.0.1"))
                .isInstanceOfSatisfying(AppException.class, error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.PROBLEM_NOT_FOUND));
    }
}
