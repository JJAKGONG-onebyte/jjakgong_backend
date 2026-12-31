package com.onebyte.backend.domain.problem.dto;

import com.onebyte.backend.domain.problem.entity.ProblemType;

import java.util.List;

/** 정답·해설은 제출 전까지 내려주지 않는다. options는 단답형이면 null */
public record ProblemResponse(Long problemId, int number, ProblemType problemType,
                              String question, List<Option> options) {

    public record Option(String optionId, String text) {
    }
}
