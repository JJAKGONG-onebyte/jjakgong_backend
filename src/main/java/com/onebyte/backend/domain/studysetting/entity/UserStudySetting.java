package com.onebyte.backend.domain.studysetting.entity;

import com.onebyte.backend.domain.user.entity.User;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;

/** 사용자별 학습 설정 (users와 1:1, PK = user_id) */
@Entity
@Table(name = "user_study_setting")
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserStudySetting {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    /** 세션당 학습 시간(분) */
    @Column(nullable = false)
    private int studyMinutes;

    /** 휴식 시간(분) */
    @Column(nullable = false)
    private int breakMinutes;

    @Column(nullable = false)
    private boolean focusTrackingEnabled;

    @Column(nullable = false)
    private boolean webcamEnabled;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private FocusSensitivity focusSensitivity;

    /** 마지막으로 사용한 학습 화면 모드 (다음 학습 때 기본값) */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ScreenMode screenMode;

    @LastModifiedDate
    @Column(nullable = false)
    private LocalDateTime updatedAt;

    /** 기본값으로 생성: 50분 / 10분 / 트래킹 OFF / 웹캠 ON / NORMAL / 영상 통화형 */
    public static UserStudySetting createDefault(User user) {
        UserStudySetting setting = new UserStudySetting();
        setting.user = user;
        setting.studyMinutes = 50;
        setting.breakMinutes = 10;
        setting.focusTrackingEnabled = false;
        setting.webcamEnabled = true;
        setting.focusSensitivity = FocusSensitivity.NORMAL;
        setting.screenMode = ScreenMode.VIDEO_CALL;
        return setting;
    }

    /** 단속 강도 변경. 다음에 시작하는 학습 세션부터 적용된다 (세션 시작 시 복사) */
    public void changeFocusSensitivity(FocusSensitivity focusSensitivity) {
        this.focusSensitivity = focusSensitivity;
    }

    /** 마지막으로 사용한 학습 화면 모드 저장 */
    public void changeScreenMode(ScreenMode screenMode) {
        this.screenMode = screenMode;
    }

    /** 뽀모도로 학습/휴식 시간 변경 */
    public void updatePomodoro(int studyMinutes, int breakMinutes) {
        this.studyMinutes = studyMinutes;
        this.breakMinutes = breakMinutes;
    }

    /** 집중 트래킹 ON/OFF. 켜면 웹캠도 함께 켜진다 (트래킹은 웹캠이 필요) */
    public void changeFocusTracking(boolean enabled) {
        this.focusTrackingEnabled = enabled;
        this.webcamEnabled = enabled;
    }

    /** 웹캠 ON/OFF. 끄면 집중 트래킹도 함께 꺼진다 */
    public void changeWebcam(boolean enabled) {
        this.focusTrackingEnabled = enabled;
        this.webcamEnabled = enabled;
    }
}
