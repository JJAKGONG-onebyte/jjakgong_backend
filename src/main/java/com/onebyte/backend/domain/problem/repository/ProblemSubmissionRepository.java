package com.onebyte.backend.domain.problem.repository;

import com.onebyte.backend.domain.problem.entity.ProblemSubmission;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProblemSubmissionRepository extends JpaRepository<ProblemSubmission, Long> {

    boolean existsByProblem_Id(Long problemId);

    long countByProblem_Session_Id(Long sessionId);

    long countByProblem_Session_IdAndCorrectTrue(Long sessionId);
}
