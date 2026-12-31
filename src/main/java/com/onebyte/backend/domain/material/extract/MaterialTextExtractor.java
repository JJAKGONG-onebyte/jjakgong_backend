package com.onebyte.backend.domain.material.extract;

/** 학습 자료에서 텍스트 추출 (PDF 담당자가 구현) */
public interface MaterialTextExtractor {

    /** 읽을 수 있는 텍스트가 없으면 빈 문자열 */
    String extract(Long materialId);
}
