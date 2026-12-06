package com.onebyte.backend.domain.focus.controller;

import com.onebyte.backend.domain.focus.dto.CalibrationRequest;
import com.onebyte.backend.domain.focus.dto.CalibrationResponse;
import com.onebyte.backend.domain.focus.dto.CalibrationSaveResponse;
import com.onebyte.backend.domain.focus.service.FocusCalibrationService;
import com.onebyte.backend.global.internal.InternalApiKeyInterceptor;
import com.onebyte.backend.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "내부 API (AI 서버 전용)", description = "X-Internal-Api-Key 헤더로 인증. 브라우저에서 호출하지 않는다.")
@RestController
@RequestMapping("/internal/study-sessions")
@RequiredArgsConstructor
public class InternalCalibrationController {

    private final FocusCalibrationService focusCalibrationService;

    @Operation(summary = "캘리브레이션 기준값 저장", description = "세션 중 다시 캘리브레이션하면 덮어쓴다.")
    @SecurityRequirements
    @Parameter(name = InternalApiKeyInterceptor.HEADER, in = ParameterIn.HEADER, required = true,
            description = "AI 서버 전용 서비스 키")
    @PutMapping("/{sessionId}/calibration")
    public ResponseEntity<ApiResponse<CalibrationSaveResponse>> save(
            @PathVariable Long sessionId,
            @RequestBody(required = false) CalibrationRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(focusCalibrationService.save(sessionId, request)));
    }

    @Operation(summary = "캘리브레이션 기준값 조회", description = "WebSocket 재연결 시 AI 서버가 호출한다. 종료된 세션이면 409.")
    @SecurityRequirements
    @Parameter(name = InternalApiKeyInterceptor.HEADER, in = ParameterIn.HEADER, required = true,
            description = "AI 서버 전용 서비스 키")
    @GetMapping("/{sessionId}/calibration")
    public ResponseEntity<ApiResponse<CalibrationResponse>> get(@PathVariable Long sessionId) {
        return ResponseEntity.ok(ApiResponse.ok(focusCalibrationService.get(sessionId)));
    }
}
