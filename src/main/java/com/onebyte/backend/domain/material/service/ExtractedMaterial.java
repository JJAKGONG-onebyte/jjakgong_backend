package com.onebyte.backend.domain.material.service;

import java.util.List;

/**
 * 학습 자료에서 추출한 텍스트.
 *
 * @param materialName 표시 이름 (사용자가 변경한 이름)
 * @param pages        텍스트가 있는 페이지만 원본 순서대로 (비어 있지 않음)
 */
public record ExtractedMaterial(Long materialId, String materialName, List<Page> pages) {

    /**
     * @param page PDF 페이지 번호 (1부터, 원본 기준). TXT는 null
     */
    public record Page(Integer page, String text) {
    }
}
