package com.onebyte.backend.domain.problem.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 객관식은 optionId, 단답형은 입력한 답 */
public record SubmissionRequest(@NotBlank @Size(max = 200) String answer) {
}
