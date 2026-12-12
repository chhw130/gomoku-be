package com.concave.game.websocket;

import com.concave.game.message.ClientMessage;
import com.concave.game.message.GameError;
import com.concave.game.message.ServerMessage;
import com.concave.room.domain.Player;
import com.concave.room.domain.Room;
import com.concave.room.service.RoomService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.time.Clock;
import java.util.List;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class GameWebSocketHandler extends TextWebSocketHandler {

	static final CloseStatus ROOM_NOT_FOUND = new CloseStatus(4404, "ROOM_NOT_FOUND");
	static final CloseStatus ROOM_FULL = new CloseStatus(4409, "ROOM_FULL");
	static final int CHAT_MAX_LENGTH = 200;

	private static final int SEND_TIME_LIMIT_MS = 5_000;
	private static final int BUFFER_SIZE_LIMIT = 64 * 1024;

	private final RoomService roomService;
	private final JsonMapper jsonMapper;
	private final Clock clock;

	@Override
	public void afterConnectionEstablished(WebSocketSession session) throws IOException {
		Optional<Room> found = roomService.find(roomIdOf(session));
		if (found.isEmpty()) {
			session.close(ROOM_NOT_FOUND);
			return;
		}
		Room room = found.get();
		WebSocketSession safeSession = new ConcurrentWebSocketSessionDecorator(session, SEND_TIME_LIMIT_MS, BUFFER_SIZE_LIMIT);
		synchronized (room) {
			if (!room.join(safeSession)) {
				session.close(room.isClosed() ? ROOM_NOT_FOUND : ROOM_FULL);
				return;
			}
			broadcastRoomState(room);
			room.findPlayer(session.getId())
					.ifPresent(player -> broadcast(room, new ServerMessage.Joined(room.colorOf(player))));
		}
		log.info("입장 room={} session={}", room.getId(), session.getId());
	}

	@Override
	protected void handleTextMessage(WebSocketSession session, TextMessage message) {
		Optional<Room> found = roomService.find(roomIdOf(session));
		if (found.isEmpty()) {
			return;
		}
		Room room = found.get();
		synchronized (room) {
			room.findPlayer(session.getId()).ifPresent(player -> handle(room, player, message.getPayload()));
		}
	}

	@Override
	public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
		roomService.find(roomIdOf(session)).ifPresent(room -> {
			synchronized (room) {
				room.leave(session.getId(), clock.instant()).ifPresent(color -> {
					broadcast(room, new ServerMessage.Left(color));
					broadcastRoomState(room);
					log.info("퇴장 room={} session={} status={}", room.getId(), session.getId(), status);
				});
			}
		});
	}

	private void handle(Room room, Player sender, String payload) {
		ClientMessage message;
		try {
			message = jsonMapper.readValue(payload, ClientMessage.class);
		} catch (JacksonException e) {
			send(sender, ServerMessage.ErrorMessage.of(GameError.INVALID_MESSAGE));
			return;
		}
		switch (message) {
			case ClientMessage.Ready ready -> handleReady(room, sender, ready);
			case ClientMessage.Chat chat -> handleChat(room, sender, chat);
			case ClientMessage.Typing typing -> handleTyping(room, sender, typing);
		}
	}

	private void handleReady(Room room, Player sender, ClientMessage.Ready message) {
		boolean started = room.ready(sender.getSession().getId(), message.ready());
		if (started) {
			room.getPlayers().forEach(player -> send(player, new ServerMessage.Start(room.colorOf(player))));
			log.info("대국 시작 room={}", room.getId());
			return;
		}
		broadcastRoomState(room);
	}

	private void handleChat(Room room, Player sender, ClientMessage.Chat message) {
		String text = message.text() == null ? "" : message.text().strip();
		if (text.isEmpty() || text.length() > CHAT_MAX_LENGTH) {
			send(sender, ServerMessage.ErrorMessage.of(GameError.INVALID_CHAT));
			return;
		}
		broadcast(room, new ServerMessage.Chat(room.colorOf(sender), text, clock.instant()));
	}

	private void handleTyping(Room room, Player sender, ClientMessage.Typing message) {
		ServerMessage typing = new ServerMessage.Typing(room.colorOf(sender), message.typing());
		room.getPlayers().stream()
				.filter(player -> player != sender)
				.forEach(player -> send(player, typing));
	}

	private void broadcast(Room room, ServerMessage message) {
		room.getPlayers().forEach(player -> send(player, message));
	}

	private void broadcastRoomState(Room room) {
		List<Player> players = room.getPlayers();
		List<ServerMessage.PlayerState> states = players.stream()
				.map(player -> new ServerMessage.PlayerState(room.colorOf(player), player.isReady()))
				.toList();
		players.forEach(player -> send(player, new ServerMessage.RoomState(room.colorOf(player), states)));
	}

	private void send(Player player, ServerMessage message) {
		WebSocketSession session = player.getSession();
		try {
			String json = jsonMapper.writerFor(ServerMessage.class).writeValueAsString(message);
			session.sendMessage(new TextMessage(json));
		} catch (IOException e) {
			log.warn("전송 실패 session={}", session.getId(), e);
		}
	}

	private String roomIdOf(WebSocketSession session) {
		URI uri = session.getUri();
		String path = uri == null ? "" : uri.getPath();
		return path.substring(path.lastIndexOf('/') + 1);
	}
}
