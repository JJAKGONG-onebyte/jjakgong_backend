package com.onebyte.backend.domain.studyrecord.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.onebyte.backend.domain.problem.dto.ProblemResponse;
import com.onebyte.backend.domain.problem.entity.ProblemType;

import java.time.LocalDateTime;
import java.util.List;

/** 복습하기 화면에서 이전 학습 기록을 보여주기 위한 상세 */
public record StudyRecordDetailResponse(
        Long sessionId,
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime startedAt,
        int recordedMinutes,
        /** 자료가 삭제됐거나 자료 없이 학습했으면 null */
        Long materialId,
        String materialName,
        boolean reviewable,
        StudyRecordPageResponse.ProblemStats problemStats,
        List<ProblemItem> problems
) {

    public record ProblemItem(
            Long problemId,
            int number,
            ProblemType problemType,
            String question,
            /** 객관식 보기, 단답형은 null */
            List<ProblemResponse.Option> options,
            /** 객관식이면 optionId */
            String correctAnswer,
            String explanation,
            /** 제출하지 않은 문제는 false */
            boolean submitted,
            String submittedAnswer,
            /** 제출하지 않았으면 null */
            Boolean correct
    ) {
    }
}
