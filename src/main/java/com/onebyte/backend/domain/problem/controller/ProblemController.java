package com.onebyte.backend.domain.problem.controller;

import com.onebyte.backend.domain.problem.dto.ProblemResponse;
import com.onebyte.backend.domain.problem.dto.SubmissionRequest;
import com.onebyte.backend.domain.problem.dto.SubmissionResponse;
import com.onebyte.backend.domain.problem.service.ProblemService;
import com.onebyte.backend.global.response.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/study-sessions")
@RequiredArgsConstructor
public class ProblemController {

    private final ProblemService problemService;

    @PostMapping("/{sessionId}/problems")
    public ApiResponse<ProblemResponse> create(@AuthenticationPrincipal Long userId,
                                               @PathVariable Long sessionId) {
        return ApiResponse.ok(problemService.create(userId, sessionId));
    }

    @PostMapping("/{problemId}/submissions")
    public ApiResponse<SubmissionResponse> submit(@AuthenticationPrincipal Long userId,
                                                  @PathVariable Long problemId,
                                                  @Valid @RequestBody SubmissionRequest request) {
        return ApiResponse.ok(problemService.submit(userId, problemId, request.answer()));
    }
}
