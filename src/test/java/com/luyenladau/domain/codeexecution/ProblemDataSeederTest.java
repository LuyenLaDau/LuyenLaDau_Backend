package com.luyenladau.domain.codeexecution;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.luyenladau.config.ProblemDataSeeder;
import com.luyenladau.domain.codeexecution.entity.*;
import com.luyenladau.domain.codeexecution.repository.*;
import org.junit.jupiter.api.Test;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.Optional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProblemDataSeederTest {
    private final ProblemRepository problems = mock(ProblemRepository.class);
    private final ProblemSeedStateRepository state = mock(ProblemSeedStateRepository.class);
    private final ProblemDataSeeder seeder = new ProblemDataSeeder(problems, new ObjectMapper(), state);

    @Test void initializesAFreshDatabaseOnlyOnce() throws Exception {
        AtomicBoolean initialized = new AtomicBoolean();
        when(state.existsById(anyString())).thenAnswer(invocation -> initialized.get());
        when(state.save(any())).thenAnswer(invocation -> { initialized.set(true); return invocation.getArgument(0); });
        seeder.run();
        seeder.run();
        verify(problems, times(7)).save(any(Problem.class));
        verify(problems, times(1)).count();
        verify(state, times(1)).save(any());
    }

    @Test void adoptsExistingDatabaseWithoutOverwritingEditsOrRestoringMissingDefaults() throws Exception {
        when(problems.count()).thenReturn(2L);
        seeder.run();
        verify(problems).count();
        verify(problems).findByCode("#001");
        verifyNoMoreInteractions(problems);
        verify(state).save(any(ProblemSeedState.class));
    }

    @Test void doesNotRecreateDefaultsAfterAdminDeletesEveryProblem() throws Exception {
        when(state.existsById(anyString())).thenReturn(true);
        seeder.run();
        verifyNoInteractions(problems);
    }

    @Test void repairsOnlyTheKnownInvalidLegacyAnswerWithoutReplacingAdminContent() throws Exception {
        var problem = Problem.builder().description("Admin edited description").boilerplateCode("admin code").build();
        var invalid = TestCase.builder().id(1L).input("1 5 3 7 2\n9").expectedOutput("1 3").build();
        var custom = TestCase.builder().id(2L).input("custom").expectedOutput("custom output").build();
        problem.getTestCases().add(invalid);
        problem.getTestCases().add(custom);
        when(problems.count()).thenReturn(1L);
        when(problems.findByCode("#001")).thenReturn(Optional.of(problem));
        seeder.run();
        assertThat(invalid.getExpectedOutput()).isEqualTo("3 4");
        assertThat(problem.getDescription()).isEqualTo("Admin edited description");
        assertThat(problem.getBoilerplateCode()).isEqualTo("admin code");
        assertThat(problem.getTestCases()).containsExactly(invalid, custom);
        assertThat(custom.getExpectedOutput()).isEqualTo("custom output");
    }

    @Test void doesNotMarkInitializationCompleteIfSeedingFails() {
        when(problems.save(any())).thenThrow(new IllegalStateException("database unavailable"));
        assertThatThrownBy(() -> seeder.run()).isInstanceOf(IllegalStateException.class);
        verify(state, never()).save(any());
    }
}
