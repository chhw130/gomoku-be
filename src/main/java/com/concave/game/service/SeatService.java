package com.concave.game.service;

import com.concave.game.message.ServerMessage;
import com.concave.room.domain.Departure;
import com.concave.room.domain.GameOverReason;
import com.concave.room.domain.JoinResult;
import com.concave.room.domain.Player;
import com.concave.room.domain.Room;
import com.concave.room.service.RoomService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class SeatService {

	static final CloseStatus REPLACED = new CloseStatus(4001, "REPLACED");
	static final Duration RECONNECT_GRACE = Duration.ofSeconds(30);

	private final RoomService roomService;
	private final GameMessageSender messageSender;
	private final Clock clock;

	public JoinResult.Outcome join(String roomId, String playerId, WebSocketSession session) {
		Optional<Room> found = roomService.find(roomId);
		if (found.isEmpty()) {
			return JoinResult.Outcome.CLOSED;
		}
		Room room = found.get();
		synchronized (room) {
			JoinResult result = room.join(playerId, session);
			switch (result.outcome()) {
				case JOINED -> {
					messageSender.broadcastRoomState(room);
					messageSender.broadcast(room, new ServerMessage.Joined(result.player().getColor()));
				}
				case RECONNECTED -> {
					messageSender.broadcastRoomState(room);
					messageSender.sendToOthers(room, result.player(), new ServerMessage.Reconnected(result.player().getColor()));
				}
				case REPLACED -> {
					closeQuietly(result.replacedSession(), REPLACED);
					messageSender.broadcastRoomState(room);
				}
				case FULL, CLOSED -> {
				}
			}
			log.info("접속 room={} session={} result={}", room.getId(), session.getId(), result.outcome());
			return result.outcome();
		}
	}

	public void disconnect(String roomId, String sessionId, CloseStatus status) {
		roomService.find(roomId).ifPresent(room -> {
			synchronized (room) {
				room.disconnect(sessionId, clock.instant()).ifPresent(color -> {
					messageSender.broadcast(room, new ServerMessage.Disconnected(color, RECONNECT_GRACE.toSeconds()));
					messageSender.broadcastRoomState(room);
					log.info("연결 끊김 room={} session={} status={}", room.getId(), sessionId, status);
				});
			}
		});
	}

	void leave(Room room, Player sender) {
		WebSocketSession session = sender.getSession();
		notifyDeparture(room, room.leave(session.getId(), clock.instant()));
		closeQuietly(session, CloseStatus.NORMAL);
	}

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
		departure.leftColors().forEach(color -> messageSender.broadcast(room, new ServerMessage.Left(color)));
		departure.winner().ifPresent(winner ->
				messageSender.broadcast(room, new ServerMessage.GameOver(winner, GameOverReason.OPPONENT_LEFT)));
		messageSender.broadcastRoomState(room);
		log.info("퇴장 room={} colors={} winner={}", room.getId(), departure.leftColors(), departure.winner().orElse(null));
	}

	private void closeQuietly(WebSocketSession session, CloseStatus status) {
		try {
			session.close(status);
		} catch (IOException e) {
			log.warn("종료 실패 session={}", session.getId(), e);
		}
	}
}
