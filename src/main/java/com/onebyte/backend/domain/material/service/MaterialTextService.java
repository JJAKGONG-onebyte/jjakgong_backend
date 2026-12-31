package com.onebyte.backend.domain.material.service;

import com.onebyte.backend.domain.material.entity.MaterialFileType;
import com.onebyte.backend.domain.material.entity.StudyMaterial;
import com.onebyte.backend.domain.material.repository.StudyMaterialRepository;
import com.onebyte.backend.domain.material.storage.FileStorage;
import com.onebyte.backend.global.exception.CustomException;
import com.onebyte.backend.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

/**
 * AI 기능(질문·자료 설명, 문제 생성)에서 쓰는 자료 텍스트 조회.
 * 파일을 읽고 추출하는 동안 DB 커넥션을 잡지 않도록 트랜잭션을 걸지 않는다.
 * 호출하는 쪽도 트랜잭션 밖에서 부르는 것이 좋다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MaterialTextService {

    private final StudyMaterialRepository studyMaterialRepository;
    private final FileStorage fileStorage;
    private final MaterialTextExtractor materialTextExtractor;

    /**
     * 본인 자료의 텍스트를 페이지별로 추출한다.
     * 없거나 남의 자료면 MATERIAL_NOT_FOUND, 텍스트를 읽을 수 없으면 TEXT_EXTRACTION_FAILED.
     */
    public ExtractedMaterial extract(Long userId, Long materialId) {
        StudyMaterial material = studyMaterialRepository.findByIdAndUser_Id(materialId, userId)
                .orElseThrow(() -> new CustomException(ErrorCode.MATERIAL_NOT_FOUND));
        MaterialFileType type = MaterialFileType.valueOf(material.getFileType().toUpperCase(Locale.ROOT));

        byte[] content = read(material.getFilePath());
        return new ExtractedMaterial(material.getId(), material.getName(), materialTextExtractor.extract(type, content));
    }

    private byte[] read(String key) {
        try (InputStream in = fileStorage.open(key)) {
            return in.readAllBytes();
        } catch (IOException e) {
            log.error("자료 파일 읽기 실패 key={}", key, e);
            throw new CustomException(ErrorCode.FILE_STORAGE_FAILED);
        }
    }
}
