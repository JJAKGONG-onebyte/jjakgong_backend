package com.onebyte.backend.domain.problem.dto;

/** correctAnswer는 객관식이면 optionId. 개수는 이 세션의 누적 */
public record SubmissionResponse(boolean correct, String submittedAnswer, String correctAnswer,
                                 String explanation, int solvedCount, int correctCount, int wrongCount) {
}
