package com.luyenladau.domain.evaluation.repository;

public interface CvEvaluationHistoryView {
    java.util.UUID getId();
    String getCandidateName();
    String getFileName();
    String getFileSize();
    java.time.Instant getCreatedAt();
    Double getTotalScore();
    Double getAtsScore();
    String getVerdict();
    String getTargetRole();
    String getRubricsJson();
}
