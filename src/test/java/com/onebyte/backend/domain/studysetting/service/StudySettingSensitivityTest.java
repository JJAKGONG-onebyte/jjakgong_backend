package com.onebyte.backend.domain.studysetting.service;

import com.onebyte.backend.domain.auth.dto.LoginResponse;
import com.onebyte.backend.domain.auth.dto.LoginRequest;
import com.onebyte.backend.domain.auth.dto.SignupRequest;
import com.onebyte.backend.domain.auth.service.AuthService;
import com.onebyte.backend.domain.character.repository.BaseCharacterRepository;
import com.onebyte.backend.domain.studysession.dto.SessionResponse;
import com.onebyte.backend.domain.studysession.dto.StartSessionRequest;
import com.onebyte.backend.domain.studysession.service.StudySessionService;
import com.onebyte.backend.domain.studysetting.dto.FocusSensitivityRequest;
import com.onebyte.backend.domain.studysetting.entity.FocusSensitivity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/** 단속 강도 설정 → 조회 → 다음 학습 세션 반영을 실제 DB로 검증한다 (로컬 MySQL 환경) */
@SpringBootTest
@Transactional
class StudySettingSensitivityTest {

    @Autowired StudySettingService studySettingService;
    @Autowired StudySessionService studySessionService;
    @Autowired AuthService authService;
    @Autowired BaseCharacterRepository baseCharacterRepository;

    private Long signup(String email) {
        Long characterId = baseCharacterRepository.findAll().get(0).getCharacterId();
        authService.signup(new SignupRequest(email, "test1234", "tester", characterId));
        LoginResponse login = authService.login(new LoginRequest(email, "test1234"));
        return login.userId();
    }

    @Test
    void 기본값은_NORMAL() {
        Long userId = signup("sensitivity-default@test.com");
        assertThat(studySettingService.getSettings(userId).focusSensitivity()).isEqualTo(FocusSensitivity.NORMAL);
    }

    @Test
    void 단속_강도를_바꾸면_설정_조회에_반영된다() {
        Long userId = signup("sensitivity-update@test.com");

        var response = studySettingService.updateFocusSensitivity(userId, new FocusSensitivityRequest(FocusSensitivity.HIGH));

        assertThat(response.focusSensitivity()).isEqualTo(FocusSensitivity.HIGH);
        assertThat(studySettingService.getSettings(userId).focusSensitivity()).isEqualTo(FocusSensitivity.HIGH);
    }

    @Test
    void 바꾼_단속_강도는_다음_학습_세션에_담긴다() {
        Long userId = signup("sensitivity-session@test.com");
        studySettingService.updateFocusSensitivity(userId, new FocusSensitivityRequest(FocusSensitivity.LOW));

        SessionResponse session = studySessionService.start(userId, new StartSessionRequest(null, null, null, null));

        assertThat(session.focusSensitivity()).isEqualTo(FocusSensitivity.LOW);
    }
}
