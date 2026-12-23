package com.concave.game.service;

import com.concave.game.message.ClientMessage;
import com.concave.game.message.GameError;
import com.concave.game.message.ServerMessage;
import com.concave.room.domain.Player;
import com.concave.room.domain.Room;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;

@Service
@RequiredArgsConstructor
public class ChatService {

	static final int CHAT_MAX_LENGTH = 200;

	private final GameMessageSender messageSender;
	private final Clock clock;

	void chat(Room room, Player sender, ClientMessage.Chat message) {
		String text = message.text() == null ? "" : message.text().strip();
		if (text.isEmpty() || text.length() > CHAT_MAX_LENGTH) {
			messageSender.send(sender, ServerMessage.ErrorMessage.of(GameError.INVALID_CHAT));
			return;
		}
		messageSender.broadcast(room, new ServerMessage.Chat(sender.getColor(), text, clock.instant()));
	}

	void typing(Room room, Player sender, ClientMessage.Typing message) {
		messageSender.sendToOthers(room, sender, new ServerMessage.Typing(sender.getColor(), message.typing()));
	}
}
