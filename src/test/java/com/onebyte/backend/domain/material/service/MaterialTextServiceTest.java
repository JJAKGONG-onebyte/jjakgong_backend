package com.onebyte.backend.domain.material.service;

import com.onebyte.backend.domain.material.entity.StudyMaterial;
import com.onebyte.backend.domain.material.repository.StudyMaterialRepository;
import com.onebyte.backend.domain.material.storage.FileStorage;
import com.onebyte.backend.global.exception.CustomException;
import com.onebyte.backend.global.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MaterialTextServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long MATERIAL_ID = 12L;
    private static final String KEY = "materials/1/a.txt";

    @Mock StudyMaterialRepository studyMaterialRepository;
    @Mock FileStorage fileStorage;

    private MaterialTextService service;

    @BeforeEach
    void setUp() {
        service = new MaterialTextService(studyMaterialRepository, fileStorage, new MaterialTextExtractor());
    }

    private void givenMaterial() {
        StudyMaterial material = StudyMaterial.builder()
                .name("운영체제 정리").originFileName("a.txt").fileType("TXT").fileSize(1).filePath(KEY).build();
        ReflectionTestUtils.setField(material, "id", MATERIAL_ID);
        when(studyMaterialRepository.findByIdAndUser_Id(MATERIAL_ID, USER_ID)).thenReturn(Optional.of(material));
    }

    private void assertError(ErrorCode code) {
        assertThatThrownBy(() -> service.extract(USER_ID, MATERIAL_ID))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(code);
    }

    /** close 호출 여부를 기록하는 스트림 */
    private static class TrackedStream extends ByteArrayInputStream {
        private boolean closed;

        TrackedStream(String text) {
            super(text.getBytes(StandardCharsets.UTF_8));
        }

        @Override
        public void close() throws IOException {
            closed = true;
            super.close();
        }
    }

    @Test
    void 자료_정보와_추출한_텍스트를_반환하고_스트림을_닫는다() {
        givenMaterial();
        TrackedStream stream = new TrackedStream("교착상태");
        when(fileStorage.open(KEY)).thenReturn(stream);

        ExtractedMaterial result = service.extract(USER_ID, MATERIAL_ID);

        assertThat(result.materialId()).isEqualTo(MATERIAL_ID);
        assertThat(result.materialName()).isEqualTo("운영체제 정리");
        assertThat(result.pages()).containsExactly(new ExtractedMaterial.Page(null, "교착상태"));
        assertThat(stream.closed).isTrue();
    }

    @Test
    void 추출에_실패해도_스트림을_닫는다() {
        givenMaterial();
        TrackedStream stream = new TrackedStream(" ");
        when(fileStorage.open(KEY)).thenReturn(stream);

        assertError(ErrorCode.TEXT_EXTRACTION_FAILED);
        assertThat(stream.closed).isTrue();
    }

    @Test
    void 없거나_다른_사용자의_자료면_파일을_열지_않는다() {
        when(studyMaterialRepository.findByIdAndUser_Id(MATERIAL_ID, USER_ID)).thenReturn(Optional.empty());

        assertError(ErrorCode.MATERIAL_NOT_FOUND);
        verifyNoInteractions(fileStorage);
    }

    @Test
    void 저장소에_파일이_없으면_그_오류를_그대로_전달한다() {
        givenMaterial();
        when(fileStorage.open(KEY)).thenThrow(new CustomException(ErrorCode.MATERIAL_FILE_MISSING));

        assertError(ErrorCode.MATERIAL_FILE_MISSING);
    }

    @Test
    void 파일을_읽다_실패하면_FILE_STORAGE_FAILED() {
        givenMaterial();
        when(fileStorage.open(KEY)).thenReturn(new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("disk error");
            }
        });

        assertError(ErrorCode.FILE_STORAGE_FAILED);
    }
}
