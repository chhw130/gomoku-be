package com.concave.game.websocket;

import com.concave.game.message.ClientMessage;
import com.concave.game.service.GameMessageDispatcher;
import com.concave.game.service.SeatService;
import com.concave.room.domain.JoinResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class GameWebSocketHandler extends TextWebSocketHandler {

	static final CloseStatus BAD_PLAYER_ID = new CloseStatus(4400, "BAD_PLAYER_ID");
	static final CloseStatus ROOM_NOT_FOUND = new CloseStatus(4404, "ROOM_NOT_FOUND");
	static final CloseStatus ROOM_FULL = new CloseStatus(4409, "ROOM_FULL");

	private static final int SEND_TIME_LIMIT_MS = 5_000;
	private static final int BUFFER_SIZE_LIMIT = 64 * 1024;

	private final SeatService seatService;
	private final GameMessageDispatcher messageDispatcher;
	private final JsonMapper jsonMapper;

	@Override
	public void afterConnectionEstablished(WebSocketSession session) throws IOException {
		Optional<String> playerId = playerIdOf(session);
		if (playerId.isEmpty()) {
			session.close(BAD_PLAYER_ID);
			return;
		}
		WebSocketSession safeSession = new ConcurrentWebSocketSessionDecorator(session, SEND_TIME_LIMIT_MS, BUFFER_SIZE_LIMIT);
		JoinResult.Outcome outcome = seatService.join(roomIdOf(session), playerId.get(), safeSession);
		switch (outcome) {
			case FULL -> session.close(ROOM_FULL);
			case CLOSED -> session.close(ROOM_NOT_FOUND);
			case JOINED, RECONNECTED, REPLACED -> {
			}
		}
	}

	@Override
	protected void handleTextMessage(WebSocketSession session, TextMessage textMessage) {
		String roomId = roomIdOf(session);
		ClientMessage message;
		try {
			message = jsonMapper.readValue(textMessage.getPayload(), ClientMessage.class);
		} catch (JacksonException e) {
			messageDispatcher.rejectInvalidMessage(roomId, session.getId());
			return;
		}
		messageDispatcher.handle(roomId, session.getId(), message);
	}

	@Override
	public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
		seatService.disconnect(roomIdOf(session), session.getId(), status);
	}

	private Optional<String> playerIdOf(WebSocketSession session) {
		URI uri = session.getUri();
		if (uri == null) {
			return Optional.empty();
		}
		String raw = UriComponentsBuilder.fromUri(uri).build().getQueryParams().getFirst("playerId");
		if (raw == null) {
			return Optional.empty();
		}
		try {
			return Optional.of(UUID.fromString(raw).toString());
		} catch (IllegalArgumentException e) {
			return Optional.empty();
		}
	}

	private String roomIdOf(WebSocketSession session) {
		URI uri = session.getUri();
		String path = uri == null ? "" : uri.getPath();
		return path.substring(path.lastIndexOf('/') + 1);
	}
}
