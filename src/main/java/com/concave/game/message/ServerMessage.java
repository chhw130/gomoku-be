package com.concave.game.message;

import com.concave.room.domain.Color;
import com.concave.room.domain.GameOverReason;
import com.concave.room.domain.Move;
import com.concave.room.domain.RoomStatus;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import java.time.Instant;
import java.util.List;

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
		@JsonSubTypes.Type(value = ServerMessage.RoomState.class, name = "ROOM_STATE"),
		@JsonSubTypes.Type(value = ServerMessage.Joined.class, name = "JOINED"),
		@JsonSubTypes.Type(value = ServerMessage.Left.class, name = "LEFT"),
		@JsonSubTypes.Type(value = ServerMessage.Disconnected.class, name = "DISCONNECTED"),
		@JsonSubTypes.Type(value = ServerMessage.Reconnected.class, name = "RECONNECTED"),
		@JsonSubTypes.Type(value = ServerMessage.GameOver.class, name = "GAME_OVER"),
		@JsonSubTypes.Type(value = ServerMessage.Chat.class, name = "CHAT"),
		@JsonSubTypes.Type(value = ServerMessage.Typing.class, name = "TYPING"),
		@JsonSubTypes.Type(value = ServerMessage.Start.class, name = "START"),
		@JsonSubTypes.Type(value = ServerMessage.Moved.class, name = "MOVED"),
		@JsonSubTypes.Type(value = ServerMessage.Turn.class, name = "TURN"),
		@JsonSubTypes.Type(value = ServerMessage.TurnTimeout.class, name = "TURN_TIMEOUT"),
		@JsonSubTypes.Type(value = ServerMessage.ErrorMessage.class, name = "ERROR")
})
public sealed interface ServerMessage {

	record RoomState(
			Color me,
			RoomStatus status,
			Color winner,
			GameOverReason reason,
			Color turn,
			Long turnRemainingMs,
			List<PlayerState> players,
			List<Move> moves
	) implements ServerMessage {
	}

	record PlayerState(Color color, boolean ready, boolean connected) {
	}

	record Joined(Color color) implements ServerMessage {
	}

	record Left(Color color) implements ServerMessage {
	}

	record Disconnected(Color color, long graceSeconds) implements ServerMessage {
	}

	record Reconnected(Color color) implements ServerMessage {
	}

	record GameOver(Color winner, GameOverReason reason) implements ServerMessage {
	}

	record Chat(Color from, String text, Instant sentAt) implements ServerMessage {
	}

	record Typing(Color color, boolean typing) implements ServerMessage {
	}

	record Start(Color color) implements ServerMessage {
	}

	record Moved(int x, int y, Color color) implements ServerMessage {
	}

	record Turn(Color color, long remainingMs) implements ServerMessage {
	}

	record TurnTimeout(Color color) implements ServerMessage {
	}

	record ErrorMessage(String code, String message) implements ServerMessage {

		public static ErrorMessage of(GameError error) {
			return new ErrorMessage(error.name(), error.getMessage());
		}
	}
}
