package com.concave.game.message;

import com.concave.room.domain.Color;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import java.time.Instant;
import java.util.List;

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
		@JsonSubTypes.Type(value = ServerMessage.RoomState.class, name = "ROOM_STATE"),
		@JsonSubTypes.Type(value = ServerMessage.Joined.class, name = "JOINED"),
		@JsonSubTypes.Type(value = ServerMessage.Left.class, name = "LEFT"),
		@JsonSubTypes.Type(value = ServerMessage.Chat.class, name = "CHAT"),
		@JsonSubTypes.Type(value = ServerMessage.Typing.class, name = "TYPING"),
		@JsonSubTypes.Type(value = ServerMessage.Start.class, name = "START"),
		@JsonSubTypes.Type(value = ServerMessage.ErrorMessage.class, name = "ERROR")
})
public sealed interface ServerMessage {

	record RoomState(Color me, List<PlayerState> players) implements ServerMessage {
	}

	record PlayerState(Color color, boolean ready) {
	}

	record Joined(Color color) implements ServerMessage {
	}

	record Left(Color color) implements ServerMessage {
	}

	record Chat(Color from, String text, Instant sentAt) implements ServerMessage {
	}

	record Typing(Color color, boolean typing) implements ServerMessage {
	}

	record Start(Color color) implements ServerMessage {
	}

	record ErrorMessage(String code, String message) implements ServerMessage {

		public static ErrorMessage of(GameError error) {
			return new ErrorMessage(error.name(), error.getMessage());
		}
	}
}
