package com.concave.game.message;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
		@JsonSubTypes.Type(value = ClientMessage.Ready.class, name = "READY"),
		@JsonSubTypes.Type(value = ClientMessage.Chat.class, name = "CHAT")
})
public sealed interface ClientMessage {

	record Ready(boolean ready) implements ClientMessage {
	}

	record Chat(String text) implements ClientMessage {
	}
}
