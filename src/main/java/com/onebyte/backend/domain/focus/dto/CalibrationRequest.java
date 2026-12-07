package com.onebyte.backend.domain.focus.dto;

public record CalibrationRequest(
        CalibrationView screenView,
        CalibrationView materialView,
        Integer sampleCount
) {
}
