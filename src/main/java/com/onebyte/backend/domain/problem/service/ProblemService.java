package com.onebyte.backend.domain.problem.service;

import com.onebyte.backend.domain.material.service.ExtractedMaterial;
import com.onebyte.backend.domain.material.service.MaterialTextService;
import com.onebyte.backend.domain.problem.dto.ProblemResponse;
import com.onebyte.backend.domain.problem.dto.SubmissionResponse;
import com.onebyte.backend.domain.problem.entity.Problem;
import com.onebyte.backend.domain.problem.entity.ProblemSubmission;
import com.onebyte.backend.domain.problem.entity.ProblemType;
import com.onebyte.backend.domain.problem.repository.ProblemRepository;
import com.onebyte.backend.domain.problem.repository.ProblemSubmissionRepository;
import com.onebyte.backend.domain.studysession.entity.StudySession;
import com.onebyte.backend.domain.studysession.repository.StudySessionRepository;
import com.onebyte.backend.global.exception.CustomException;
import com.onebyte.backend.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/** LLM 호출 동안 DB 커넥션을 잡지 않도록 트랜잭션을 나눠서 처리한다. */
@Service
@RequiredArgsConstructor
public class ProblemService {

    private final StudySessionRepository studySessionRepository;
    private final ProblemRepository problemRepository;
    private final ProblemSubmissionRepository submissionRepository;
    private final MaterialTextService materialTextService;
    private final ProblemAi problemAi;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate tx;

    /** 생성 중인 세션 (중복 클릭 방지, 서버 1대 기준) */
    private final Set<Long> generating = ConcurrentHashMap.newKeySet();

    private record Plan(ProblemResponse existing, Long materialId, ProblemType type, List<String> previous) {
    }

    private record Target(Long sessionId, ProblemType type, String question, String correctAnswer) {
    }

    public ProblemResponse create(Long userId, Long sessionId) {
        Plan plan = tx.execute(status -> plan(userId, sessionId));
        if (plan.existing() != null) {
            return plan.existing();
        }
        if (!generating.add(sessionId)) {
            throw new CustomException(ErrorCode.PROBLEM_GENERATION_IN_PROGRESS);
        }
        try {
            ExtractedMaterial extracted = materialTextService.extract(userId, plan.materialId());
            String text = extracted.pages().stream()
                    .map(ExtractedMaterial.Page::text)
                    .collect(Collectors.joining("\n\n"));
            ProblemAi.Generated g = problemAi.generate(plan.type(), text, plan.previous());
            return tx.execute(status -> save(userId, sessionId, plan, g));
        } finally {
            generating.remove(sessionId);
        }
    }

    public SubmissionResponse submit(Long userId, Long problemId, String answer) {
        Target target = tx.execute(status -> {
            Problem p = findProblem(userId, problemId);
            if (submissionRepository.existsByProblem_Id(problemId)) {
                throw new CustomException(ErrorCode.PROBLEM_ALREADY_SUBMITTED);
            }
            return new Target(p.getSession().getId(), p.getProblemType(), p.getQuestion(), p.getCorrectAnswer());
        });

        String submitted = answer.strip();
        boolean correct = normalize(submitted).equals(normalize(target.correctAnswer()));
        if (!correct && target.type() == ProblemType.SHORT_ANSWER) {
            correct = problemAi.isSameAnswer(target.question(), target.correctAnswer(), submitted);
        }

        boolean result = correct;
        try {
            return tx.execute(status -> {
                Problem p = findProblem(userId, problemId);
                submissionRepository.saveAndFlush(ProblemSubmission.builder()
                        .problem(p).submittedAnswer(submitted).correct(result).build());
                if (!p.getSession().isEnded()) {
                    p.getSession().updateLastActivity();
                }
                int solved = (int) submissionRepository.countByProblem_Session_Id(target.sessionId());
                int right = (int) submissionRepository.countByProblem_Session_IdAndCorrectTrue(target.sessionId());
                return new SubmissionResponse(result, submitted, p.getCorrectAnswer(), p.getExplanation(),
                        solved, right, solved - right);
            });
        } catch (DataIntegrityViolationException e) {
            throw new CustomException(ErrorCode.PROBLEM_ALREADY_SUBMITTED);
        }
    }

    private Plan plan(Long userId, Long sessionId) {
        StudySession session = findActiveSession(userId, sessionId);
        if (session.getMaterial() == null) {
            throw new CustomException(ErrorCode.MATERIAL_REQUIRED);
        }
        session.updateLastActivity();
        Long materialId = session.getMaterial().getId();

        // 안 푼 문제가 있으면 새로 만들지 않고 그대로 돌려준다
        List<Problem> unsolved = problemRepository.findUnsolved(sessionId, materialId, Limit.of(1));
        if (!unsolved.isEmpty()) {
            return new Plan(toResponse(unsolved.get(0)), materialId, null, List.of());
        }
        ProblemType type = problemRepository.countBySession_Id(sessionId) % 2 == 0
                ? ProblemType.MULTIPLE_CHOICE : ProblemType.SHORT_ANSWER;
        List<String> previous = problemRepository
                .findTop20ByUser_IdAndMaterial_IdOrderByIdDesc(userId, materialId)
                .stream().map(Problem::getQuestion).toList();
        return new Plan(null, materialId, type, previous);
    }

    private ProblemResponse save(Long userId, Long sessionId, Plan plan, ProblemAi.Generated g) {
        StudySession session = findActiveSession(userId, sessionId);
        // 생성하는 사이에 자료가 바뀌거나 삭제된 경우
        if (session.getMaterial() == null || !session.getMaterial().getId().equals(plan.materialId())) {
            throw new CustomException(ErrorCode.MATERIAL_NOT_FOUND);
        }
        session.updateLastActivity();
        Problem problem = problemRepository.save(Problem.builder()
                .session(session)
                .user(session.getUser())
                .material(session.getMaterial())
                .problemType(plan.type())
                .question(g.question())
                .options(g.options() == null ? null : objectMapper.writeValueAsString(g.options()))
                .correctAnswer(g.correctAnswer())
                .explanation(g.explanation())
                .build());
        return toResponse(problem);
    }

    private StudySession findActiveSession(Long userId, Long sessionId) {
        StudySession session = studySessionRepository.findByIdAndUser_Id(sessionId, userId)
                .orElseThrow(() -> new CustomException(ErrorCode.SESSION_NOT_FOUND));
        if (session.isEnded()) {
            throw new CustomException(ErrorCode.SESSION_ALREADY_ENDED);
        }
        return session;
    }

    private Problem findProblem(Long userId, Long problemId) {
        return problemRepository.findByIdAndUser_Id(problemId, userId)
                .orElseThrow(() -> new CustomException(ErrorCode.PROBLEM_NOT_FOUND));
    }

    private ProblemResponse toResponse(Problem p) {
        List<ProblemResponse.Option> options = p.getOptions() == null ? null
                : objectMapper.readValue(p.getOptions(), new TypeReference<List<ProblemResponse.Option>>() {
                });
        int number = (int) problemRepository.countBySession_IdAndIdLessThanEqual(p.getSession().getId(), p.getId());
        return new ProblemResponse(p.getId(), number, p.getProblemType(), p.getQuestion(), options);
    }

    private String normalize(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFKC).replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    }
}
