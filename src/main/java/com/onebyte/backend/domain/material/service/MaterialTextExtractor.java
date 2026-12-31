package com.onebyte.backend.domain.material.service;

import com.onebyte.backend.domain.material.entity.MaterialFileType;
import com.onebyte.backend.global.exception.CustomException;
import com.onebyte.backend.global.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;

/**
 * 파일 내용에서 텍스트를 추출한다. 텍스트를 하나도 얻지 못하면 TEXT_EXTRACTION_FAILED.
 * 스캔 PDF처럼 글자가 이미지로만 들어 있는 자료는 지원하지 않는다. (OCR 없음)
 */
@Slf4j
@Component
public class MaterialTextExtractor {

    private static final Charset MS949 = Charset.forName("MS949");
    private static final String BOM = "\uFEFF";

    public List<ExtractedMaterial.Page> extract(MaterialFileType type, byte[] content) {
        List<ExtractedMaterial.Page> pages = switch (type) {
            case PDF -> extractPdf(content);
            case TXT -> extractTxt(content);
        };
        if (pages.isEmpty()) {
            throw new CustomException(ErrorCode.TEXT_EXTRACTION_FAILED);
        }
        return pages;
    }

    /** 페이지별로 추출한다. 텍스트가 없는 페이지는 빼되 나머지 페이지 번호는 원본 그대로 둔다. */
    private List<ExtractedMaterial.Page> extractPdf(byte[] content) {
        try (PDDocument document = Loader.loadPDF(content)) {
            PDFTextStripper stripper = new PDFTextStripper();
            List<ExtractedMaterial.Page> pages = new ArrayList<>();
            for (int page = 1; page <= document.getNumberOfPages(); page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                addIfPresent(pages, page, stripper.getText(document));
            }
            return pages;
        } catch (IOException | RuntimeException e) {
            // 암호가 걸렸거나(InvalidPasswordException) 손상된 PDF. 손상 정도에 따라 런타임 예외도 발생한다
            log.warn("PDF 텍스트 추출 실패: {}", e.toString());
            throw new CustomException(ErrorCode.TEXT_EXTRACTION_FAILED);
        }
    }

    private List<ExtractedMaterial.Page> extractTxt(byte[] content) {
        List<ExtractedMaterial.Page> pages = new ArrayList<>();
        addIfPresent(pages, null, decode(content));
        return pages;
    }

    /** UTF-8로 읽고, UTF-8이 아니면 Windows 메모장 등에서 저장한 MS949로 읽는다 */
    private String decode(byte[] content) {
        try {
            String text = decodeStrictly(content, StandardCharsets.UTF_8);
            return text.startsWith(BOM) ? text.substring(BOM.length()) : text;
        } catch (CharacterCodingException notUtf8) {
            try {
                return decodeStrictly(content, MS949);
            } catch (CharacterCodingException e) {
                log.warn("TXT 인코딩을 알 수 없음");
                throw new CustomException(ErrorCode.TEXT_EXTRACTION_FAILED);
            }
        }
    }

    /** 잘못된 바이트를 대체 문자로 바꾸지 않고 예외를 던진다 (newDecoder의 기본 동작) */
    private String decodeStrictly(byte[] content, Charset charset) throws CharacterCodingException {
        return charset.newDecoder().decode(ByteBuffer.wrap(content)).toString();
    }

    private void addIfPresent(List<ExtractedMaterial.Page> pages, Integer page, String rawText) {
        String text = clean(rawText);
        if (!text.isEmpty()) {
            pages.add(new ExtractedMaterial.Page(page, text));
        }
    }

    /** 자모가 분리된 한글(NFD)을 합치고, 줄바꿈을 통일하고, NUL 문자와 앞뒤 공백을 제거한다 */
    private String clean(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFC)
                .replace("\u0000", "")
                .replace("\r\n", "\n")
                .strip();
    }
}
