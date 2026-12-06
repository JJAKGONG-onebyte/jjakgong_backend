package com.onebyte.backend.domain.focus.service;

import com.onebyte.backend.domain.studysession.dto.SessionResponse.FocusStreamResponse;
import com.onebyte.backend.domain.studysession.entity.StudySession;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.UUID;

/**
 * 집중 감지 WebSocket(AI 서버) 접속 토큰 발급.
 *
 * 토큰 계약 (AI 서버 app/auth.py와 동일해야 함)
 * - HS256, 비밀키 focus-stream.secret (로그인 JWT와 다른 키)
 * - 클레임: type="FOCUS_STREAM", sessionId, userId, focusSensitivity, exp
 *
 * 비밀키가 설정되지 않은 환경(팀원 로컬 등)에서는 focusStream을 null로 응답한다.
 */
@Slf4j
@Component
public class FocusStreamTokenIssuer {

    static final String TOKEN_TYPE = "FOCUS_STREAM";
    private static final int MIN_SECRET_BYTES = 32;

    private final SecretKey key;
    private final String url;
    private final Duration ttl;

    public FocusStreamTokenIssuer(
            @Value("${focus-stream.secret:}") String secret,
            @Value("${focus-stream.url:ws://localhost:8000/ws/focus}") String url,
            @Value("${focus-stream.expiration-minutes:120}") long expirationMinutes) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < MIN_SECRET_BYTES) {
            log.warn("focus-stream.secret이 없거나 32바이트 미만이라 focusStream을 발급하지 않습니다 (응답에서 null).");
            this.key = null;
        } else {
            this.key = Keys.hmacShaKeyFor(bytes);
        }
        this.url = url;
        this.ttl = Duration.ofMinutes(expirationMinutes);
    }

    /** 트래킹 ON인 진행 중 세션이면 새 토큰을 발급한다. 아니면 null. */
    public FocusStreamResponse issue(StudySession session) {
        if (key == null || !session.isFocusTrackingEnabled() || session.isEnded()) {
            return null;
        }
        Instant now = Instant.now();
        Instant expiresAt = now.plus(ttl);
        Long userId = session.getUser().getId();
        String sensitivity = session.getFocusSensitivity() != null
                ? session.getFocusSensitivity().name() : "NORMAL";

        String token = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(String.valueOf(userId))
                .claim("type", TOKEN_TYPE)
                .claim("sessionId", session.getId())
                .claim("userId", userId)
                .claim("focusSensitivity", sensitivity)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(key, Jwts.SIG.HS256)   // 키 길이와 상관없이 HS256 고정 (AI 서버가 HS256만 받음)
                .compact();

        return new FocusStreamResponse(url, token, LocalDateTime.ofInstant(expiresAt, ZoneId.systemDefault()));
    }
}
