package com.onebyte.backend.domain.studyrecord.repository;

import com.onebyte.backend.domain.problem.entity.ProblemType;

/** 세션에서 나온 문제 한 건과 제출 결과 (제출 전이면 submittedAnswer·correct가 null) */
public record ProblemHistoryRow(
        Long problemId,
        ProblemType problemType,
        String question,
        String options,
        String correctAnswer,
        String explanation,
        String submittedAnswer,
        Boolean correct
) {
}
