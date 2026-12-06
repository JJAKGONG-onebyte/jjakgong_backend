package com.onebyte.backend.domain.focus.service;

import com.onebyte.backend.domain.focus.dto.CalibrationRequest;
import com.onebyte.backend.domain.focus.dto.CalibrationResponse;
import com.onebyte.backend.domain.focus.dto.CalibrationSaveResponse;
import com.onebyte.backend.domain.focus.dto.CalibrationView;
import com.onebyte.backend.domain.focus.entity.FocusCalibration;
import com.onebyte.backend.domain.focus.repository.FocusCalibrationRepository;
import com.onebyte.backend.domain.studysession.entity.StudySession;
import com.onebyte.backend.domain.studysession.repository.StudySessionRepository;
import com.onebyte.backend.global.exception.CustomException;
import com.onebyte.backend.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.util.stream.Stream;

/** 캘리브레이션 기준값 저장·조회 (AI 서버 → 메인 서버 내부 API) */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FocusCalibrationService {

    private static final double MAX_ANGLE = 180.0;

    private final FocusCalibrationRepository focusCalibrationRepository;
    private final StudySessionRepository studySessionRepository;
    private final ObjectMapper objectMapper;

    /** 저장 (세션 중 다시 하면 덮어쓰기) */
    @Transactional
    public CalibrationSaveResponse save(Long sessionId, CalibrationRequest request) {
        validate(request);
        StudySession session = getOpenSession(sessionId);

        String screen = objectMapper.writeValueAsString(request.screenView());
        String material = request.materialView() == null ? null
                : objectMapper.writeValueAsString(request.materialView());

        FocusCalibration calibration = focusCalibrationRepository.findById(sessionId)
                .map(existing -> {
                    existing.update(screen, material, request.sampleCount());
                    return existing;
                })
                .orElseGet(() -> focusCalibrationRepository.save(FocusCalibration.builder()
                        .session(session)
                        .screenView(screen)
                        .materialView(material)
                        .sampleCount(request.sampleCount())
                        .build()));
        return new CalibrationSaveResponse(sessionId, calibration.getCalibratedAt());
    }

    /**
     * 조회 (WebSocket 재연결 시 AI 서버가 호출).
     * 종료된 세션이면 409 → AI 서버가 4009로 연결을 끊는다.
     */
    public CalibrationResponse get(Long sessionId) {
        getOpenSession(sessionId);
        FocusCalibration calibration = focusCalibrationRepository.findById(sessionId)
                .orElseThrow(() -> new CustomException(ErrorCode.CALIBRATION_NOT_FOUND));
        return new CalibrationResponse(
                sessionId,
                objectMapper.readValue(calibration.getScreenView(), CalibrationView.class),
                calibration.getMaterialView() == null ? null
                        : objectMapper.readValue(calibration.getMaterialView(), CalibrationView.class),
                calibration.getSampleCount(),
                calibration.getCalibratedAt()
        );
    }

    private StudySession getOpenSession(Long sessionId) {
        StudySession session = studySessionRepository.findById(sessionId)
                .orElseThrow(() -> new CustomException(ErrorCode.SESSION_NOT_FOUND));
        if (session.isEnded()) {
            throw new CustomException(ErrorCode.SESSION_ALREADY_ENDED);
        }
        return session;
    }

    private void validate(CalibrationRequest request) {
        if (request == null || request.sampleCount() == null || request.sampleCount() < 1
                || !isValidView(request.screenView())
                || (request.materialView() != null && !isValidView(request.materialView()))) {
            throw new CustomException(ErrorCode.INVALID_CALIBRATION);
        }
    }

    /** 각도는 -180~180도, 눈·입·얼굴 크기는 0~1 */
    private boolean isValidView(CalibrationView v) {
        if (v == null) {
            return false;
        }
        boolean anglesOk = Stream.of(v.headYaw(), v.headPitch(), v.headRoll())
                .allMatch(a -> a != null && Double.isFinite(a) && Math.abs(a) <= MAX_ANGLE);
        boolean ratiosOk = Stream.of(v.leftEyeOpenness(), v.rightEyeOpenness(), v.mouthOpenness(), v.faceSize())
                .allMatch(r -> r != null && Double.isFinite(r) && r >= 0 && r <= 1);
        return anglesOk && ratiosOk;
    }
}
