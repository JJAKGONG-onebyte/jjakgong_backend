package com.onebyte.backend.domain.studysession.service;

import com.onebyte.backend.domain.focus.service.FocusStreamTokenIssuer;
import com.onebyte.backend.domain.material.entity.StudyMaterial;
import com.onebyte.backend.domain.studysession.dto.ActiveSessionResponse;
import com.onebyte.backend.domain.studysession.dto.BreakEndResponse;
import com.onebyte.backend.domain.studysession.dto.BreakStartResponse;
import com.onebyte.backend.domain.studysession.dto.ChangeMaterialRequest;
import com.onebyte.backend.domain.studysession.dto.EndSessionResponse;
import com.onebyte.backend.domain.studysession.dto.FocusTrackingRequest;
import com.onebyte.backend.domain.studysession.dto.FocusTrackingResponse;
import com.onebyte.backend.domain.studysession.dto.MaterialChangeResponse;
import com.onebyte.backend.domain.studysession.dto.HeartbeatResponse;
import com.onebyte.backend.domain.studysession.dto.SessionResponse;
import com.onebyte.backend.domain.studysession.dto.StartSessionRequest;
import com.onebyte.backend.domain.studysession.entity.StudyBreak;
import com.onebyte.backend.domain.studysession.entity.StudySession;
import com.onebyte.backend.domain.studysession.repository.StudyBreakRepository;
import com.onebyte.backend.domain.studysession.repository.StudySessionRepository;
import com.onebyte.backend.domain.studysetting.entity.ScreenMode;
import com.onebyte.backend.domain.studysetting.entity.UserStudySetting;
import com.onebyte.backend.domain.user.entity.User;
import com.onebyte.backend.global.exception.CustomException;
import com.onebyte.backend.global.exception.ErrorCode;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StudySessionService {

    private final StudySessionRepository studySessionRepository;
    private final StudyBreakRepository studyBreakRepository;
    private final StudySessionCloser studySessionCloser;
    private final StudySessionFinder studySessionFinder;
    private final StudySessionStatsReader studySessionStatsReader;
    private final FocusStreamTokenIssuer focusStreamTokenIssuer;
    // User, UserStudySetting, StudyMaterial은 다른 담당 도메인이라 Repository가 생기기 전까지 EntityManager로 조회
    private final EntityManager em;

    /** 학습 시작 */
    @Transactional
    public SessionResponse start(Long userId, StartSessionRequest request) {
        LocalDateTime now = LocalDateTime.now();

        // 1. 진행 중 세션 확인: 최근 활동이 있으면 409, 10분 넘게 활동이 없으면 자동 종료
        Optional<StudySession> ongoing = studySessionRepository
                .findFirstByUser_IdAndEndedAtIsNullOrderByStartedAtDesc(userId);
        if (ongoing.isPresent()) {
            StudySession active = ongoing.get();
            if (!studySessionCloser.isInactive(active, now)) {
                throw new CustomException(ErrorCode.ACTIVE_SESSION_EXISTS);
            }
            studySessionCloser.closeAsInactive(active);
        }

        User user = em.getReference(User.class, userId);
        UserStudySetting setting = getOrCreateSetting(user, userId);

        // 2. 집중 트래킹: 요청값이 없으면 설정의 트래킹 && 웹캠
        boolean focusTrackingEnabled;
        if (request.focusTrackingEnabled() == null) {
            focusTrackingEnabled = setting.isFocusTrackingEnabled() && setting.isWebcamEnabled();
        } else if (request.focusTrackingEnabled() && !setting.isWebcamEnabled()) {
            throw new CustomException(ErrorCode.WEBCAM_DISABLED);
        } else {
            focusTrackingEnabled = request.focusTrackingEnabled();
        }

        // 3. 학습 화면 모드: 요청값이 있으면 다음 학습 기본값으로 저장
        ScreenMode screenMode = setting.getScreenMode();
        if (request.screenMode() != null) {
            screenMode = request.screenMode();
            setting.changeScreenMode(screenMode);
        }

        StudySession session = StudySession.builder()
                .user(user)
                .material(findOwnedMaterial(request.materialId(), userId))
                .studyMinutes(setting.getStudyMinutes())
                .breakMinutes(setting.getBreakMinutes())
                .pomodoroEnabled(request.pomodoroEnabled() == null || request.pomodoroEnabled())
                .focusTrackingEnabled(focusTrackingEnabled)
                .focusSensitivity(setting.getFocusSensitivity())
                .screenMode(screenMode)
                .build();

        StudySession saved = studySessionRepository.save(session);
        return SessionResponse.from(saved, focusStreamTokenIssuer.issue(saved));
    }

    /**
     * 진행 중 세션 조회 (새로고침·재접속 시 복구용).
     * 10분 넘게 활동이 없던 세션은 마지막 활동 시각 기준으로 종료하고 404를 던진다.
     */
    @Transactional(noRollbackFor = CustomException.class)
    public ActiveSessionResponse getActive(Long userId) {
        StudySession session = studySessionRepository
                .findFirstByUser_IdAndEndedAtIsNullOrderByStartedAtDesc(userId)
                .orElseThrow(() -> new CustomException(ErrorCode.NO_ACTIVE_SESSION));

        if (studySessionCloser.isInactive(session, LocalDateTime.now())) {
            studySessionCloser.closeAsInactive(session);
            throw new CustomException(ErrorCode.NO_ACTIVE_SESSION);
        }

        StudyBreak currentBreak = studyBreakRepository
                .findFirstBySession_IdAndEndedAtIsNull(session.getId())
                .orElse(null);
        // 새로고침·토큰 만료 시 재연결할 수 있게 매번 새 토큰을 발급
        return ActiveSessionResponse.of(session, sumEndedBreakSeconds(session.getId()), currentBreak,
                focusStreamTokenIssuer.issue(session));
    }

    /** 세션 활동 유지 (학습 화면이 1분마다 호출) */
    @Transactional(noRollbackFor = CustomException.class)
    public HeartbeatResponse heartbeat(Long sessionId, Long userId) {
        StudySession session = studySessionFinder.getActiveSession(sessionId, userId);
        return new HeartbeatResponse(session.getId(), session.getLastActivityAt());
    }

    /** 휴식 시작 */
    @Transactional(noRollbackFor = CustomException.class)
    public BreakStartResponse startBreak(Long sessionId, Long userId) {
        StudySession session = studySessionFinder.getActiveSession(sessionId, userId);

        if (studyBreakRepository.findFirstBySession_IdAndEndedAtIsNull(session.getId()).isPresent()) {
            throw new CustomException(ErrorCode.ALREADY_ON_BREAK);
        }
        StudyBreak studyBreak = studyBreakRepository.save(StudyBreak.start(session));
        return BreakStartResponse.of(studyBreak, session.getBreakMinutes());
    }

    /** 휴식 종료 */
    @Transactional(noRollbackFor = CustomException.class)
    public BreakEndResponse endBreak(Long sessionId, Long userId) {
        StudySession session = studySessionFinder.getActiveSession(sessionId, userId);

        StudyBreak studyBreak = studyBreakRepository
                .findFirstBySession_IdAndEndedAtIsNull(session.getId())
                .orElseThrow(() -> new CustomException(ErrorCode.NOT_ON_BREAK));
        studyBreak.end(LocalDateTime.now());

        return BreakEndResponse.of(studyBreak, sumEndedBreakSeconds(session.getId()));
    }

    /**
     * 학습 종료 (종료 버튼).
     * 10분 넘게 활동이 없던 세션은 마지막 활동 시각 기준으로 자동 종료하고 409를 던진다.
     */
    @Transactional(noRollbackFor = CustomException.class)
    public EndSessionResponse end(Long sessionId, Long userId) {
        StudySession session = studySessionFinder.getOwnedSession(sessionId, userId);
        LocalDateTime now = LocalDateTime.now();

        if (session.isEnded()) {
            throw new CustomException(ErrorCode.SESSION_ALREADY_ENDED);
        }
        if (studySessionCloser.isInactive(session, now)) {
            studySessionCloser.closeAsInactive(session);
            throw new CustomException(ErrorCode.SESSION_ALREADY_ENDED);
        }
        studySessionCloser.closeByUser(session, now);

        // 종료 시점에 꺼져 있어도 세션 중 기록된 이벤트가 있으면 통계를 반환
        EndSessionResponse.FocusEventStats focusEventStats =
                studySessionStatsReader.readFocusEventStats(session.getId());
        if (!session.isFocusTrackingEnabled() && hasNoFocusEvent(focusEventStats)) {
            focusEventStats = null;
        }
        return EndSessionResponse.of(
                session,
                sumEndedBreakSeconds(session.getId()) / 60,
                studySessionStatsReader.readProblemStats(session.getId()),
                focusEventStats
        );
    }

    /**
     * 스케줄러용: 아직 비활성 상태면 자동 종료한다.
     * 조회 이후 heartbeat가 들어왔을 수 있어서 한 번 더 확인한다.
     *
     * @return 종료했으면 true
     */
    @Transactional
    public boolean closeIfInactive(Long sessionId) {
        StudySession session = studySessionRepository.findById(sessionId).orElse(null);
        if (session == null || session.isEnded()
                || !studySessionCloser.isInactive(session, LocalDateTime.now())) {
            return false;
        }
        studySessionCloser.closeAsInactive(session);
        return true;
    }

    /** 세션 자료 변경 (한 세션에 자료 한 개, 교체 방식) */
    @Transactional(noRollbackFor = CustomException.class)
    public MaterialChangeResponse changeMaterial(Long sessionId, Long userId, ChangeMaterialRequest request) {
        StudySession session = studySessionFinder.getActiveSession(sessionId, userId);
        session.changeMaterial(findOwnedMaterial(request.materialId(), userId));
        return MaterialChangeResponse.from(session);
    }

    /** 세션 집중 트래킹 ON/OFF (이번 세션에만 적용, 학습 설정은 바꾸지 않음) */
    @Transactional(noRollbackFor = CustomException.class)
    public FocusTrackingResponse changeFocusTracking(Long sessionId, Long userId, FocusTrackingRequest request) {
        if (request == null || request.enabled() == null) {
            throw new CustomException(ErrorCode.MISSING_ENABLED);
        }
        StudySession session = studySessionFinder.getActiveSession(sessionId, userId);
        session.changeFocusTracking(request.enabled());
        return FocusTrackingResponse.from(session, focusStreamTokenIssuer.issue(session));
    }

    private boolean hasNoFocusEvent(EndSessionResponse.FocusEventStats stats) {
        return stats.awayCount() == 0 && stats.gazeOffCount() == 0
                && stats.drowsyCount() == 0 && stats.falsePositiveCount() == 0;
    }

    private long sumEndedBreakSeconds(Long sessionId) {
        long total = 0;
        for (StudyBreak studyBreak : studyBreakRepository.findAllBySession_Id(sessionId)) {
            if (!studyBreak.isOngoing()) {
                total += studyBreak.durationSecondsUntil(studyBreak.getEndedAt());
            }
        }
        return total;
    }

    private UserStudySetting getOrCreateSetting(User user, Long userId) {
        UserStudySetting setting = em.find(UserStudySetting.class, userId);
        if (setting == null) {
            setting = UserStudySetting.createDefault(user);
            em.persist(setting);
        }
        return setting;
    }

    private StudyMaterial findOwnedMaterial(Long materialId, Long userId) {
        if (materialId == null) {
            return null;
        }
        StudyMaterial material = em.find(StudyMaterial.class, materialId);
        if (material == null || !material.getUser().getId().equals(userId)) {
            throw new CustomException(ErrorCode.MATERIAL_NOT_FOUND);
        }
        return material;
    }
}
