package com.onebyte.backend.global.llm;

import java.util.Map;

/** LLM 호출 공용 인터페이스 (문제 생성·채점, 질문·설명) */
public interface LlmClient {

    /** 일반 텍스트 응답 */
    String generateText(String systemPrompt, String userPrompt);

    /** schema 형식의 JSON 문자열 응답 */
    String generateJson(String systemPrompt, String userPrompt, Map<String, Object> schema);
}
