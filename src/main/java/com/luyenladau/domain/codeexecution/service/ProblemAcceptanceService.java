package com.luyenladau.domain.codeexecution.service;

import com.luyenladau.domain.codeexecution.repository.SubmissionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/** Calculate rates from completed judged submissions, never from editable metadata. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProblemAcceptanceService {
    private final SubmissionRepository submissions;

    public Map<Long, String> rates(Collection<Long> problemIds) {
        var ids = problemIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) return Map.of();
        Map<Long, String> result = new HashMap<>();
        for (var count : submissions.acceptanceCounts(ids)) {
            if (count.getTotal() > 0) {
                result.put(count.getProblemId(), BigDecimal.valueOf(count.getAccepted()).multiply(BigDecimal.valueOf(100))
                        .divide(BigDecimal.valueOf(count.getTotal()), 1, RoundingMode.HALF_UP)
                        .stripTrailingZeros().toPlainString() + "%");
            }
        }
        return result;
    }

    public String rate(Long problemId) {
        return problemId == null ? null : rates(List.of(problemId)).get(problemId);
    }
}
