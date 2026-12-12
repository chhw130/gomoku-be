package com.concave.room.domain;

import org.springframework.web.socket.WebSocketSession;

public record JoinResult(Outcome outcome, Player player, WebSocketSession replacedSession) {

	public enum Outcome {
		JOINED,
		RECONNECTED,
		REPLACED,
		FULL,
		CLOSED
	}

	static JoinResult of(Outcome outcome, Player player) {
		return new JoinResult(outcome, player, null);
	}

	static JoinResult rejected(Outcome outcome) {
		return new JoinResult(outcome, null, null);
	}
}
