package com.concave.game.service;

import com.concave.game.message.ClientMessage;
import com.concave.game.message.GameError;
import com.concave.game.message.ServerMessage;
import com.concave.room.domain.Player;
import com.concave.room.domain.Room;
import com.concave.room.service.RoomService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.function.BiConsumer;

@Component
@RequiredArgsConstructor
public class GameMessageDispatcher {

	private final RoomService roomService;
	private final SeatService seatService;
	private final GameService gameService;
	private final ChatService chatService;
	private final GameMessageSender messageSender;

	public void handle(String roomId, String sessionId, ClientMessage message) {
		withPlayer(roomId, sessionId, (room, sender) -> dispatch(room, sender, message));
	}

	public void rejectInvalidMessage(String roomId, String sessionId) {
		withPlayer(roomId, sessionId, (room, sender) ->
				messageSender.send(sender, ServerMessage.ErrorMessage.of(GameError.INVALID_MESSAGE)));
	}

	private void dispatch(Room room, Player sender, ClientMessage message) {
		switch (message) {
			case ClientMessage.Ready ready -> gameService.ready(room, sender, ready);
			case ClientMessage.Chat chat -> chatService.chat(room, sender, chat);
			case ClientMessage.Typing typing -> chatService.typing(room, sender, typing);
			case ClientMessage.Leave leave -> seatService.leave(room, sender);
			case ClientMessage.Move move -> gameService.move(room, sender, move);
			case ClientMessage.Resign resign -> gameService.resign(room, sender);
		}
	}

	private void withPlayer(String roomId, String sessionId, BiConsumer<Room, Player> action) {
		roomService.find(roomId).ifPresent(room -> {
			synchronized (room) {
				room.findPlayer(sessionId).ifPresent(player -> action.accept(room, player));
			}
		});
	}
}
