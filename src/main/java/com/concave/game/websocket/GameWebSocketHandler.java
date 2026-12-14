package com.concave.game.websocket;

import com.concave.game.message.ClientMessage;
import com.concave.game.message.GameError;
import com.concave.room.domain.GameOverReason;
import com.concave.game.message.ServerMessage;
import com.concave.room.domain.Color;
import com.concave.room.domain.Departure;
import com.concave.room.domain.JoinResult;
import com.concave.room.domain.Move;
import com.concave.room.domain.MoveResult;
import com.concave.room.domain.Player;
import com.concave.room.domain.Room;
import com.concave.room.service.RoomService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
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
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class GameWebSocketHandler extends TextWebSocketHandler {

	static final CloseStatus REPLACED = new CloseStatus(4001, "REPLACED");
	static final CloseStatus BAD_PLAYER_ID = new CloseStatus(4400, "BAD_PLAYER_ID");
	static final CloseStatus ROOM_NOT_FOUND = new CloseStatus(4404, "ROOM_NOT_FOUND");
	static final CloseStatus ROOM_FULL = new CloseStatus(4409, "ROOM_FULL");
	static final int CHAT_MAX_LENGTH = 200;
	static final Duration RECONNECT_GRACE = Duration.ofSeconds(30);

	private static final int SEND_TIME_LIMIT_MS = 5_000;
	private static final int BUFFER_SIZE_LIMIT = 64 * 1024;

	private final RoomService roomService;
	private final JsonMapper jsonMapper;
	private final Clock clock;

	@Override
	public void afterConnectionEstablished(WebSocketSession session) throws IOException {
		Optional<String> playerId = playerIdOf(session);
		if (playerId.isEmpty()) {
			session.close(BAD_PLAYER_ID);
			return;
		}
		Optional<Room> found = roomService.find(roomIdOf(session));
		if (found.isEmpty()) {
			session.close(ROOM_NOT_FOUND);
			return;
		}
		Room room = found.get();
		WebSocketSession safeSession = new ConcurrentWebSocketSessionDecorator(session, SEND_TIME_LIMIT_MS, BUFFER_SIZE_LIMIT);
		synchronized (room) {
			JoinResult result = room.join(playerId.get(), safeSession);
			switch (result.outcome()) {
				case FULL -> session.close(ROOM_FULL);
				case CLOSED -> session.close(ROOM_NOT_FOUND);
				case JOINED -> {
					broadcastRoomState(room);
					broadcast(room, new ServerMessage.Joined(result.player().getColor()));
				}
				case RECONNECTED -> {
					broadcastRoomState(room);
					sendToOthers(room, result.player(), new ServerMessage.Reconnected(result.player().getColor()));
				}
				case REPLACED -> {
					closeQuietly(result.replacedSession(), REPLACED);
					broadcastRoomState(room);
				}
			}
			log.info("접속 room={} session={} result={}", room.getId(), session.getId(), result.outcome());
		}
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
				room.disconnect(session.getId(), clock.instant()).ifPresent(color -> {
					broadcast(room, new ServerMessage.Disconnected(color, RECONNECT_GRACE.toSeconds()));
					broadcastRoomState(room);
					log.info("연결 끊김 room={} session={} status={}", room.getId(), session.getId(), status);
				});
			}
		});
	}

	@Scheduled(fixedDelay = 5_000)
	public void expireDisconnectedPlayers() {
		Instant now = clock.instant();
		for (Room room : roomService.rooms()) {
			synchronized (room) {
				notifyDeparture(room, room.expireDisconnected(RECONNECT_GRACE, now));
			}
		}
	}

	private void notifyDeparture(Room room, Departure departure) {
		if (departure.isEmpty()) {
			return;
		}
		departure.leftColors().forEach(color -> broadcast(room, new ServerMessage.Left(color)));
		departure.winner().ifPresent(winner ->
				broadcast(room, new ServerMessage.GameOver(winner, GameOverReason.OPPONENT_LEFT)));
		broadcastRoomState(room);
		log.info("퇴장 room={} colors={} winner={}", room.getId(), departure.leftColors(), departure.winner().orElse(null));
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
			case ClientMessage.Leave leave -> handleLeave(room, sender);
			case ClientMessage.Move move -> handleMove(room, sender, move);
			case ClientMessage.Resign resign -> handleResign(room, sender);
		}
	}

	private void handleReady(Room room, Player sender, ClientMessage.Ready message) {
		boolean started = room.ready(sender.getSession().getId(), message.ready(), clock.instant());
		if (started) {
			room.getConnectedPlayers().forEach(player -> send(player, new ServerMessage.Start(player.getColor())));
			log.info("대국 시작 room={}", room.getId());
		}
		broadcastRoomState(room);
	}

	private void handleChat(Room room, Player sender, ClientMessage.Chat message) {
		String text = message.text() == null ? "" : message.text().strip();
		if (text.isEmpty() || text.length() > CHAT_MAX_LENGTH) {
			send(sender, ServerMessage.ErrorMessage.of(GameError.INVALID_CHAT));
			return;
		}
		broadcast(room, new ServerMessage.Chat(sender.getColor(), text, clock.instant()));
	}

	private void handleTyping(Room room, Player sender, ClientMessage.Typing message) {
		sendToOthers(room, sender, new ServerMessage.Typing(sender.getColor(), message.typing()));
	}

	private void handleLeave(Room room, Player sender) {
		WebSocketSession session = sender.getSession();
		notifyDeparture(room, room.leave(session.getId(), clock.instant()));
		closeQuietly(session, CloseStatus.NORMAL);
	}

	private void handleMove(Room room, Player sender, ClientMessage.Move message) {
		if (message.x() == null || message.y() == null) {
			send(sender, ServerMessage.ErrorMessage.of(GameError.INVALID_MESSAGE));
			return;
		}
		MoveResult result = room.move(sender.getSession().getId(), message.x(), message.y(), clock.instant());
		if (!result.isMoved()) {
			send(sender, ServerMessage.ErrorMessage.of(errorOf(result.outcome())));
			return;
		}
		Move move = result.move();
		broadcast(room, new ServerMessage.Moved(move.x(), move.y(), move.color()));
		if (!result.won()) {
			broadcastTurn(room);
			return;
		}
		broadcast(room, new ServerMessage.GameOver(move.color(), GameOverReason.FIVE_IN_A_ROW));
		broadcastRoomState(room);
		log.info("대국 종료 room={} winner={} moves={}", room.getId(), move.color(), room.getMoves().size());
	}

	private void handleResign(Room room, Player sender) {
		room.resign(sender.getSession().getId()).ifPresent(winner -> {
			broadcast(room, new ServerMessage.GameOver(winner, GameOverReason.RESIGNED));
			broadcastRoomState(room);
			log.info("기권 room={} winner={}", room.getId(), winner);
		});
	}

	@Scheduled(fixedDelay = 250)
	public void skipTimedOutTurns() {
		Instant now = clock.instant();
		for (Room room : roomService.rooms()) {
			synchronized (room) {
				room.skipTimedOutTurn(now).ifPresent(skipped -> {
					broadcast(room, new ServerMessage.TurnTimeout(skipped));
					broadcastTurn(room);
				});
			}
		}
	}

	private void broadcastTurn(Room room) {
		room.getTurn().ifPresent(turn -> {
			long remainingMs = room.getTurnRemaining(clock.instant()).orElseThrow().toMillis();
			broadcast(room, new ServerMessage.Turn(turn, remainingMs));
		});
	}

	private GameError errorOf(MoveResult.Outcome outcome) {
		return switch (outcome) {
			case NOT_PLAYING -> GameError.NOT_PLAYING;
			case NOT_YOUR_TURN -> GameError.NOT_YOUR_TURN;
			case OUT_OF_BOARD -> GameError.OUT_OF_BOARD;
			case OCCUPIED -> GameError.OCCUPIED;
			case MOVED -> throw new IllegalArgumentException("성공한 수는 에러가 아니다");
		};
	}

	private void broadcast(Room room, ServerMessage message) {
		room.getConnectedPlayers().forEach(player -> send(player, message));
	}

	private void sendToOthers(Room room, Player sender, ServerMessage message) {
		room.getConnectedPlayers().stream()
				.filter(player -> player != sender)
				.forEach(player -> send(player, message));
	}

	private void broadcastRoomState(Room room) {
		List<ServerMessage.PlayerState> states = room.getPlayers().stream()
				.map(player -> new ServerMessage.PlayerState(player.getColor(), player.isReady(), player.isConnected()))
				.toList();
		Color winner = room.getWinner().orElse(null);
		GameOverReason reason = room.getFinishReason().orElse(null);
		Color turn = room.getTurn().orElse(null);
		Long turnRemainingMs = room.getTurnRemaining(clock.instant()).map(Duration::toMillis).orElse(null);
		List<Move> moves = room.getMoves();
		room.getConnectedPlayers().forEach(player -> send(player, new ServerMessage.RoomState(
				player.getColor(), room.getStatus(), winner, reason, turn, turnRemainingMs, states, moves)));
	}

	private void send(Player player, ServerMessage message) {
		WebSocketSession session = player.getSession();
		try {
			String json = jsonMapper.writerFor(ServerMessage.class).writeValueAsString(message);
			session.sendMessage(new TextMessage(json));
		} catch (IOException | IllegalStateException e) {
			log.warn("전송 실패 session={}", session.getId(), e);
		}
	}

	private void closeQuietly(WebSocketSession session, CloseStatus status) {
		try {
			session.close(status);
		} catch (IOException e) {
			log.warn("종료 실패 session={}", session.getId(), e);
		}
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
