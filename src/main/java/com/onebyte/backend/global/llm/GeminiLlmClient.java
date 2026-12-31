package com.onebyte.backend.global.llm;

import com.onebyte.backend.global.exception.CustomException;
import com.onebyte.backend.global.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
public class GeminiLlmClient implements LlmClient {

    private final ObjectMapper objectMapper;
    private final RestClient restClient;
    private final String apiKey;
    private final String model;

    public GeminiLlmClient(ObjectMapper objectMapper,
                           @Value("${gemini.api-key:}") String apiKey,
                           @Value("${gemini.model:gemini-3.8-flash}") String model,
                           @Value("${gemini.timeout-seconds:30}") int timeoutSeconds) {
        this.objectMapper = objectMapper;
        this.apiKey = apiKey;
        this.model = model;

        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
        this.restClient = RestClient.builder()
                .baseUrl("https://generativelanguage.googleapis.com/v1beta")
                .requestFactory(factory)
                .build();
    }

    @Override
    public String generateText(String systemPrompt, String userPrompt) {
        return call(systemPrompt, userPrompt, Map.of());
    }

    @Override
    public String generateJson(String systemPrompt, String userPrompt, Map<String, Object> schema) {
        return call(systemPrompt, userPrompt,
                Map.of("responseMimeType", "application/json", "responseSchema", schema));
    }

    private String call(String systemPrompt, String userPrompt, Map<String, Object> config) {
        if (apiKey.isBlank()) {
            log.error("GEMINI_API_KEY가 설정되지 않았습니다.");
            throw new CustomException(ErrorCode.LLM_REQUEST_FAILED);
        }
        Map<String, Object> body = new HashMap<>();
        body.put("systemInstruction", Map.of("parts", List.of(Map.of("text", systemPrompt))));
        body.put("contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", userPrompt)))));
        if (!config.isEmpty()) {
            body.put("generationConfig", config);
        }

        try {
            String response;
            try {
                response = send(body);
            } catch (HttpServerErrorException e) {
                log.warn("Gemini 서버 오류({}), 1회 재시도", e.getStatusCode());
                response = send(body);
            }
            StringBuilder text = new StringBuilder();
            for (JsonNode part : objectMapper.readTree(response)
                    .path("candidates").path(0).path("content").path("parts")) {
                if (!part.path("thought").asBoolean(false)) {
                    text.append(part.path("text").asString(""));
                }
            }
            if (text.isEmpty()) {
                log.warn("Gemini 응답에 텍스트가 없습니다.");
                throw new CustomException(ErrorCode.LLM_REQUEST_FAILED);
            }
            return text.toString();
        } catch (RestClientException | JacksonException e) {
            log.warn("Gemini 호출 실패", e);
            throw new CustomException(ErrorCode.LLM_REQUEST_FAILED);
        }
    }

    private String send(Map<String, Object> body) {
        return restClient.post()
                .uri("/models/{model}:generateContent", model)
                .header("x-goog-api-key", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);
    }
}
