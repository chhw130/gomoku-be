package com.concave.room.domain;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import org.springframework.web.socket.WebSocketSession;

import java.time.Duration;
import java.time.Instant;

@Getter
public class Player {

	private final String playerId;
	@Setter(AccessLevel.PACKAGE)
	private Color color;
	private WebSocketSession session;
	@Setter
	private boolean ready;
	private Instant disconnectedAt;

	Player(String playerId, Color color, WebSocketSession session) {
		this.playerId = playerId;
		this.color = color;
		this.session = session;
	}

	public boolean is(String sessionId) {
		return session.getId().equals(sessionId);
	}

	public boolean isConnected() {
		return disconnectedAt == null;
	}

	void attach(WebSocketSession session) {
		this.session = session;
		this.disconnectedAt = null;
	}

	void markDisconnected(Instant now) {
		this.disconnectedAt = now;
	}

	boolean isDisconnectedFor(Duration grace, Instant now) {
		return disconnectedAt != null && !now.isBefore(disconnectedAt.plus(grace));
	}
}
