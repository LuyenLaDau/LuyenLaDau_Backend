package com.luyenladau.domain.questionbank;

import com.luyenladau.config.QuestionBankDataSeeder;
import com.luyenladau.domain.questionbank.entity.QuestionBank;
import com.luyenladau.domain.questionbank.repository.QuestionBankRepository;
import com.luyenladau.domain.questionbank.repository.QuestionBankSeedStateRepository;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;

class QuestionBankDataSeederTest {
    private final QuestionBankRepository questions = mock(QuestionBankRepository.class);
    private final QuestionBankSeedStateRepository state = mock(QuestionBankSeedStateRepository.class);
    private final QuestionBankDataSeeder seeder = new QuestionBankDataSeeder(questions, state);

    @Test void initializesNewDatabaseOnlyOnceEvenAfterAllQuestionsAreDeleted() {
        when(state.existsById(anyString())).thenReturn(false, true);
        when(questions.count()).thenReturn(0L);
        seeder.run();
        seeder.run();
        verify(questions, times(1)).saveAll(argThat(items -> {
            int count = 0; for (QuestionBank ignored : items) count++;
            return count == 40;
        }));
        verify(state, times(1)).save(any());
        verify(questions, times(1)).count();
    }

    @Test void adoptsExistingDatabaseWithoutRestoringOrOverwritingQuestions() {
        when(questions.count()).thenReturn(5L);
        seeder.run();
        verify(questions, never()).saveAll(any());
        verify(state).save(any());
    }

    @Test void preservesIntentionallyEmptyInitializedDatabase() {
        when(state.existsById(anyString())).thenReturn(true);
        seeder.run();
        verifyNoInteractions(questions);
        verify(state, never()).save(any());
    }
}
