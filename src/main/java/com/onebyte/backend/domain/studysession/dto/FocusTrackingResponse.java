package com.onebyte.backend.domain.studysession.dto;

import com.onebyte.backend.domain.studysession.dto.SessionResponse.FocusStreamResponse;
import com.onebyte.backend.domain.studysession.entity.StudySession;

public record FocusTrackingResponse(
        Long sessionId,
        boolean focusTrackingEnabled,
        FocusStreamResponse focusStream
) {
    /** focusStream: ON으로 바꾼 경우 WebSocket 접속 정보, OFF면 null */
    public static FocusTrackingResponse from(StudySession session, FocusStreamResponse focusStream) {
        return new FocusTrackingResponse(session.getId(), session.isFocusTrackingEnabled(), focusStream);
    }
}
