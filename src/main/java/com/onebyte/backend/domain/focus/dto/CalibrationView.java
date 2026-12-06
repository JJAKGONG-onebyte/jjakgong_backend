package com.onebyte.backend.domain.focus.dto;

/** 캘리브레이션 기준 자세 하나의 평균 특징값 (화면 / 책·노트) */
public record CalibrationView(
        Double headYaw,
        Double headPitch,
        Double headRoll,
        Double leftEyeOpenness,
        Double rightEyeOpenness,
        Double mouthOpenness,
        Double faceSize
) {
}
