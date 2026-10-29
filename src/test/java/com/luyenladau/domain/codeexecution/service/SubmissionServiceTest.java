package com.luyenladau.domain.codeexecution.service;

import com.luyenladau.common.enums.*;
import com.luyenladau.common.exception.*;
import com.luyenladau.domain.codeexecution.engine.ExecutionEngine;
import com.luyenladau.domain.codeexecution.entity.Submission;
import com.luyenladau.domain.codeexecution.repository.SubmissionRepository;
import org.junit.jupiter.api.Test;
import java.util.Optional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class SubmissionServiceTest {
    private final SubmissionRepository repository = mock(SubmissionRepository.class);
    private final SubmissionService service = new SubmissionServiceImpl(repository, mock(ExecutionEngine.class));

    @Test
    void ownerCanReadCodeAndResults() {
        when(repository.findByIdAndUserId("id", 10L)).thenReturn(Optional.of(Submission.builder()
                .id("id").userId(10L).language(SupportedLanguage.PYTHON).status(SubmissionStatus.SUCCESS)
                .code("print('private')").testResults("[]").build()));
        assertThat(service.getSubmission("id", 10L).getCode()).isEqualTo("print('private')");
    }

    @Test
    void anotherUserCannotReadSubmission() {
        when(repository.findByIdAndUserId("id", 20L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getSubmission("id", 20L))
                .isInstanceOfSatisfying(AppException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.SUBMISSION_NOT_FOUND));
        verify(repository, never()).findById(anyString());
    }

    @Test
    void anonymousUserCannotReadSubmission() {
        assertThatThrownBy(() -> service.getSubmission("id", null))
                .isInstanceOfSatisfying(AppException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
        verifyNoInteractions(repository);
    }
}
