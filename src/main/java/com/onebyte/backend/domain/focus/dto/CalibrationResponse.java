package com.onebyte.backend.domain.focus.dto;

import java.time.LocalDateTime;

public record CalibrationResponse(
        Long sessionId,
        CalibrationView screenView,
        CalibrationView materialView,
        int sampleCount,
        LocalDateTime calibratedAt
) {
}
