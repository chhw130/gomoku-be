package com.concave.game.service;

import com.concave.game.message.ServerMessage;
import com.concave.room.domain.Color;
import com.concave.room.domain.GameOverReason;
import com.concave.room.domain.Move;
import com.concave.room.domain.Player;
import com.concave.room.domain.Room;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class GameMessageSender {

	private final JsonMapper jsonMapper;
	private final Clock clock;

	public void send(Player player, ServerMessage message) {
		WebSocketSession session = player.getSession();
		try {
			String json = jsonMapper.writerFor(ServerMessage.class).writeValueAsString(message);
			session.sendMessage(new TextMessage(json));
		} catch (IOException | IllegalStateException e) {
			log.warn("전송 실패 session={}", session.getId(), e);
		}
	}

	public void broadcast(Room room, ServerMessage message) {
		room.getConnectedPlayers().forEach(player -> send(player, message));
	}

	public void sendToOthers(Room room, Player sender, ServerMessage message) {
		room.getConnectedPlayers().stream()
				.filter(player -> player != sender)
				.forEach(player -> send(player, message));
	}

	public void broadcastTurn(Room room) {
		room.getTurn().ifPresent(turn -> {
			long remainingMs = room.getTurnRemaining(clock.instant()).orElseThrow().toMillis();
			broadcast(room, new ServerMessage.Turn(turn, remainingMs));
		});
	}

	public void broadcastRoomState(Room room) {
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
}
