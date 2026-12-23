package com.concave.game.service;

import com.concave.game.message.ClientMessage;
import com.concave.game.message.GameError;
import com.concave.game.message.ServerMessage;
import com.concave.room.domain.GameOverReason;
import com.concave.room.domain.Move;
import com.concave.room.domain.MoveResult;
import com.concave.room.domain.Player;
import com.concave.room.domain.Room;
import com.concave.room.service.RoomService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;

@Slf4j
@Service
@RequiredArgsConstructor
public class GameService {

	private final RoomService roomService;
	private final GameMessageSender messageSender;
	private final Clock clock;

	void ready(Room room, Player sender, ClientMessage.Ready message) {
		boolean started = room.ready(sender.getSession().getId(), message.ready(), clock.instant());
		if (started) {
			room.getConnectedPlayers().forEach(player -> messageSender.send(player, new ServerMessage.Start(player.getColor())));
			log.info("대국 시작 room={}", room.getId());
		}
		messageSender.broadcastRoomState(room);
	}

	void move(Room room, Player sender, ClientMessage.Move message) {
		if (message.x() == null || message.y() == null) {
			messageSender.send(sender, ServerMessage.ErrorMessage.of(GameError.INVALID_MESSAGE));
			return;
		}
		MoveResult result = room.move(sender.getSession().getId(), message.x(), message.y(), clock.instant());
		if (!result.isMoved()) {
			messageSender.send(sender, ServerMessage.ErrorMessage.of(errorOf(result.outcome())));
			return;
		}
		Move move = result.move();
		messageSender.broadcast(room, new ServerMessage.Moved(move.x(), move.y(), move.color()));
		if (!result.won()) {
			messageSender.broadcastTurn(room);
			return;
		}
		messageSender.broadcast(room, new ServerMessage.GameOver(move.color(), GameOverReason.FIVE_IN_A_ROW));
		messageSender.broadcastRoomState(room);
		log.info("대국 종료 room={} winner={} moves={}", room.getId(), move.color(), room.getMoves().size());
	}

	void resign(Room room, Player sender) {
		room.resign(sender.getSession().getId()).ifPresent(winner -> {
			messageSender.broadcast(room, new ServerMessage.GameOver(winner, GameOverReason.RESIGNED));
			messageSender.broadcastRoomState(room);
			log.info("기권 room={} winner={}", room.getId(), winner);
		});
	}

	public void skipTimedOutTurns() {
		Instant now = clock.instant();
		for (Room room : roomService.rooms()) {
			synchronized (room) {
				room.skipTimedOutTurn(now).ifPresent(skipped -> {
					messageSender.broadcast(room, new ServerMessage.TurnTimeout(skipped));
					messageSender.broadcastTurn(room);
				});
			}
		}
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
}
