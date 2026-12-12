package com.concave.room.domain;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.web.socket.WebSocketSession;

@Getter
@RequiredArgsConstructor
public class Player {

	private final WebSocketSession session;
	@Setter
	private boolean ready;

	public boolean is(String sessionId) {
		return session.getId().equals(sessionId);
	}
}
