package com.onebyte.backend.domain.material.service;

import com.onebyte.backend.domain.material.entity.MaterialFileType;
import com.onebyte.backend.global.exception.CustomException;
import com.onebyte.backend.global.exception.ErrorCode;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MaterialTextExtractorTest {

    private static final String KOREAN = "교착상태의 4가지 조건\n상호 배제";

    private final MaterialTextExtractor extractor = new MaterialTextExtractor();

    /** 인자 하나가 한 페이지. null이면 글자가 없는 페이지 */
    private static byte[] pdf(String password, String... pageTexts) throws IOException {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (String text : pageTexts) {
                PDPage page = new PDPage();
                document.addPage(page);
                if (text == null) {
                    continue;
                }
                try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                    stream.beginText();
                    stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                    stream.newLineAtOffset(50, 700);
                    stream.showText(text);
                    stream.endText();
                }
            }
            if (password != null) {
                document.protect(new StandardProtectionPolicy("owner-" + password, password, new AccessPermission()));
            }
            document.save(out);
            return out.toByteArray();
        }
    }

    private void assertExtractionFailed(MaterialFileType type, byte[] content) {
        assertThatThrownBy(() -> extractor.extract(type, content))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.TEXT_EXTRACTION_FAILED);
    }

    private void assertTxt(byte[] content, String expected) {
        assertThat(extractor.extract(MaterialFileType.TXT, content))
                .containsExactly(new ExtractedMaterial.Page(null, expected));
    }

    @Test
    void PDF는_페이지별로_추출하고_빈_페이지를_빼도_번호는_원본을_유지한다() throws IOException {
        List<ExtractedMaterial.Page> pages =
                extractor.extract(MaterialFileType.PDF, pdf(null, "Deadlock", null, "Mutual exclusion"));

        assertThat(pages).containsExactly(
                new ExtractedMaterial.Page(1, "Deadlock"),
                new ExtractedMaterial.Page(3, "Mutual exclusion"));
    }

    @Test
    void 텍스트가_없는_PDF는_추출_실패() throws IOException {
        assertExtractionFailed(MaterialFileType.PDF, pdf(null, null, null));
    }

    @Test
    void 암호가_걸린_PDF는_추출_실패() throws IOException {
        assertExtractionFailed(MaterialFileType.PDF, pdf("secret", "Deadlock"));
    }

    @Test
    void 손상된_PDF는_추출_실패() {
        assertExtractionFailed(MaterialFileType.PDF, "%PDF-1.7 broken".getBytes(StandardCharsets.US_ASCII));
    }

    @Test
    void TXT는_UTF8과_MS949를_모두_읽고_페이지는_null() {
        assertTxt(KOREAN.getBytes(StandardCharsets.UTF_8), KOREAN);
        assertTxt(("\uFEFF" + KOREAN).getBytes(StandardCharsets.UTF_8), KOREAN);
        assertTxt(KOREAN.getBytes(Charset.forName("MS949")), KOREAN);
    }

    @Test
    void 줄바꿈과_자모가_분리된_한글을_정리한다() {
        String decomposed = Normalizer.normalize(KOREAN, Normalizer.Form.NFD).replace("\n", "\r\n");

        assertTxt(("  " + decomposed + "\r\n").getBytes(StandardCharsets.UTF_8), KOREAN);
    }

    @Test
    void 비어_있거나_인코딩을_알_수_없는_TXT는_추출_실패() {
        byte[] unknown = new byte[8];
        Arrays.fill(unknown, (byte) 0xFF);

        assertExtractionFailed(MaterialFileType.TXT, new byte[0]);
        assertExtractionFailed(MaterialFileType.TXT, " \r\n ".getBytes(StandardCharsets.UTF_8));
        assertExtractionFailed(MaterialFileType.TXT, unknown);
    }
}
