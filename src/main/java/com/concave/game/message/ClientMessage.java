package com.concave.game.message;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
		@JsonSubTypes.Type(value = ClientMessage.Ready.class, name = "READY"),
		@JsonSubTypes.Type(value = ClientMessage.Chat.class, name = "CHAT"),
		@JsonSubTypes.Type(value = ClientMessage.Typing.class, name = "TYPING"),
		@JsonSubTypes.Type(value = ClientMessage.Leave.class, name = "LEAVE"),
		@JsonSubTypes.Type(value = ClientMessage.Move.class, name = "MOVE"),
		@JsonSubTypes.Type(value = ClientMessage.Resign.class, name = "RESIGN")
})
public sealed interface ClientMessage {

	record Ready(boolean ready) implements ClientMessage {
	}

	record Chat(String text) implements ClientMessage {
	}

	record Typing(boolean typing) implements ClientMessage {
	}

	record Leave() implements ClientMessage {
	}

	record Move(Integer x, Integer y) implements ClientMessage {
	}

	record Resign() implements ClientMessage {
	}
}
