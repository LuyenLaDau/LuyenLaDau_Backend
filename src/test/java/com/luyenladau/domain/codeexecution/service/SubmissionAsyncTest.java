package com.luyenladau.domain.codeexecution.service;
import com.luyenladau.config.*;
import com.luyenladau.common.dto.request.codeexecution.SubmissionRequest;
import com.luyenladau.common.enums.*;
import com.luyenladau.domain.codeexecution.engine.ExecutionEngine;
import com.luyenladau.domain.codeexecution.entity.Submission;
import com.luyenladau.domain.codeexecution.repository.SubmissionRepository;
import com.luyenladau.domain.codeexecution.model.ExecutionResult;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class SubmissionAsyncTest {
    final SubmissionRepository repository=mock(SubmissionRepository.class);
    final ExecutionEngine engine=mock(ExecutionEngine.class);
    final SubmissionExecutor executor=mock(SubmissionExecutor.class);
    final CodeExecutionQuota quota=mock(CodeExecutionQuota.class);
    final CodeExecutionQuota.Permit permit=mock(CodeExecutionQuota.Permit.class);
    final SubmissionServiceImpl service=new SubmissionServiceImpl(repository,engine,executor,quota,mock(TransactionTemplate.class));
    @BeforeEach void setup() {
        TransactionSynchronizationManager.initSynchronization();
        when(quota.acquire(1L)).thenReturn(permit);
        when(repository.save(any())).thenAnswer(i->{Submission s=i.getArgument(0);s.setId("test-id");return s;});
    }
    @AfterEach void clear() { TransactionSynchronizationManager.clearSynchronization(); }
    SubmissionRequest request() {
        var r=new SubmissionRequest();r.setCode("print(1)");r.setLanguage("python");return r;
    }
    @Test void returnsPendingAndExecutesOnlyAfterCommitWhileHoldingQuota() {
        var response=service.createSubmission(request(),1L,"127.0.0.1");
        assertEquals(SubmissionStatus.PENDING,response.getStatus());
        verifyNoInteractions(engine,executor);verify(permit,never()).close();
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        var work=ArgumentCaptor.forClass(Runnable.class);verify(executor).execute(work.capture());
        verifyNoInteractions(engine);
        when(engine.execute(any(),any(),any(),anyInt())).thenReturn(ExecutionResult.builder().status(SubmissionStatus.SUCCESS).stdout("1").build());
        work.getValue().run();verify(permit).close();
        verify(repository,atLeastOnce()).save(argThat(s->s.getStatus()==SubmissionStatus.SUCCESS));
    }
    @Test void rollbackReleasesQuotaAndNeverExecutesCode() {
        service.createSubmission(request(),1L,"127.0.0.1");
        TransactionSynchronizationManager.getSynchronizations().forEach(s->s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        verify(permit).close();verifyNoInteractions(engine,executor);
    }
    @Test void executionFailureIsSavedAsErrorAndReleasesQuota() {
        service.createSubmission(request(),1L,"127.0.0.1");
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        var work=ArgumentCaptor.forClass(Runnable.class);verify(executor).execute(work.capture());
        when(engine.execute(any(),any(),any(),anyInt())).thenThrow(new RuntimeException("offline"));
        work.getValue().run();verify(permit).close();
        verify(repository,atLeastOnce()).save(argThat(s->s.getStatus()==SubmissionStatus.ERROR));
    }
}
