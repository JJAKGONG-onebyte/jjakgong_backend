package com.onebyte.backend.domain.problem.repository;

import com.onebyte.backend.domain.problem.entity.Problem;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProblemRepository extends JpaRepository<Problem, Long> {

    Optional<Problem> findByIdAndUser_Id(Long problemId, Long userId);

    /** 이 세션·자료에서 아직 안 푼 문제 */
    @Query("""
            select p from Problem p
            where p.session.id = :sessionId and p.material.id = :materialId
              and not exists (select s.id from ProblemSubmission s where s.problem = p)
            order by p.id
            """)
    List<Problem> findUnsolved(@Param("sessionId") Long sessionId,
                               @Param("materialId") Long materialId, Limit limit);

    /** 중복 출제 방지용 최근 문제 */
    List<Problem> findTop20ByUser_IdAndMaterial_IdOrderByIdDesc(Long userId, Long materialId);

    long countBySession_Id(Long sessionId);

    long countBySession_IdAndIdLessThanEqual(Long sessionId, Long problemId);
}
