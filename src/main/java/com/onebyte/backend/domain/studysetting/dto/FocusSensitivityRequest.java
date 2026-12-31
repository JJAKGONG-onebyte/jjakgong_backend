package com.onebyte.backend.domain.studysetting.dto;

import com.onebyte.backend.domain.studysetting.entity.FocusSensitivity;
import jakarta.validation.constraints.NotNull;

/** 단속 강도 변경 요청. 값: LOW(느슨) / NORMAL(보통) / HIGH(엄격) */
public record FocusSensitivityRequest(
        @NotNull(message = "단속 강도는 필수입니다.")
        FocusSensitivity focusSensitivity
) {
}
