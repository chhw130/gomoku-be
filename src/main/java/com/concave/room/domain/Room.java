package com.concave.room.domain;

import lombok.Getter;
import org.springframework.web.socket.WebSocketSession;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public class Room {

	public static final int CAPACITY = 2;
	public static final Duration TURN_LIMIT = Duration.ofSeconds(30);
	public static final Duration TURN_GRACE = Duration.ofMillis(300);

	@Getter
	private final String id;
	@Getter
	private final Instant createdAt;
	private final List<Player> players = new ArrayList<>(CAPACITY);
	private RoomStatus status = RoomStatus.WAITING;
	private Instant emptySince;
	private boolean closed;
	private Color winner;
	private Board board = new Board();
	private Color turn = Color.BLACK;
	private Instant turnDeadline;
	private GameOverReason finishReason;

	public Room(String id, Instant createdAt) {
		this.id = id;
		this.createdAt = createdAt;
		this.emptySince = createdAt;
	}

	public synchronized boolean isClosed() {
		return closed;
	}

	public synchronized RoomStatus getStatus() {
		return status;
	}

	public synchronized Optional<Color> getWinner() {
		return Optional.ofNullable(winner);
	}

	public synchronized Optional<GameOverReason> getFinishReason() {
		return Optional.ofNullable(finishReason);
	}

	public synchronized Optional<Duration> getTurnRemaining(Instant now) {
		if (status != RoomStatus.PLAYING) {
			return Optional.empty();
		}
		Duration remaining = Duration.between(now, turnDeadline);
		return Optional.of(remaining.isNegative() ? Duration.ZERO : remaining);
	}

	public synchronized Optional<Color> getTurn() {
		return status == RoomStatus.PLAYING ? Optional.of(turn) : Optional.empty();
	}

	public synchronized List<Move> getMoves() {
		return board.getMoves();
	}

	public synchronized int getPlayerCount() {
		return players.size();
	}

	public synchronized List<Player> getPlayers() {
		return players.stream().sorted(Comparator.comparing(Player::getColor)).toList();
	}

	public synchronized List<Player> getConnectedPlayers() {
		return getPlayers().stream().filter(Player::isConnected).toList();
	}

	public synchronized JoinResult join(String playerId, WebSocketSession session) {
		if (closed) {
			return JoinResult.rejected(JoinResult.Outcome.CLOSED);
		}
		Optional<Player> existing = players.stream().filter(player -> player.getPlayerId().equals(playerId)).findFirst();
		if (existing.isPresent()) {
			Player player = existing.get();
			if (player.isConnected()) {
				WebSocketSession replaced = player.getSession();
				player.attach(session);
				return new JoinResult(JoinResult.Outcome.REPLACED, player, replaced);
			}
			player.attach(session);
			return JoinResult.of(JoinResult.Outcome.RECONNECTED, player);
		}
		if (status == RoomStatus.PLAYING || players.size() >= CAPACITY) {
			return JoinResult.rejected(JoinResult.Outcome.FULL);
		}
		if (status == RoomStatus.FINISHED) {
			resetToWaiting();
		}
		Player player = new Player(playerId, hasColor(Color.BLACK) ? Color.WHITE : Color.BLACK, session);
		players.add(player);
		emptySince = null;
		return JoinResult.of(JoinResult.Outcome.JOINED, player);
	}

	public synchronized Optional<Color> disconnect(String sessionId, Instant now) {
		Optional<Player> found = findPlayer(sessionId).filter(Player::isConnected);
		found.ifPresent(player -> player.markDisconnected(now));
		return found.map(Player::getColor);
	}

	public synchronized Departure expireDisconnected(Duration grace, Instant now) {
		return remove(players.stream().filter(player -> player.isDisconnectedFor(grace, now)).toList(), now);
	}

	public synchronized Departure leave(String sessionId, Instant now) {
		return remove(findPlayer(sessionId).stream().toList(), now);
	}

	private Departure remove(List<Player> leaving, Instant now) {
		if (leaving.isEmpty()) {
			return Departure.NONE;
		}
		players.removeAll(leaving);
		List<Color> leftColors = leaving.stream().map(Player::getColor).sorted().toList();
		Optional<Color> newWinner = Optional.empty();
		if (status == RoomStatus.PLAYING) {
			newWinner = players.stream().findFirst().map(Player::getColor);
			finish(newWinner.orElse(null), GameOverReason.OPPONENT_LEFT);
		} else if (status == RoomStatus.WAITING) {
			players.forEach(player -> {
				player.setReady(false);
				player.setColor(Color.BLACK);
			});
		} else {
			players.forEach(player -> player.setReady(false));
		}
		if (players.isEmpty()) {
			emptySince = now;
		}
		return new Departure(leftColors, newWinner);
	}

	public synchronized boolean ready(String sessionId, boolean ready, Instant now) {
		if (status == RoomStatus.PLAYING) {
			return false;
		}
		findPlayer(sessionId).ifPresent(player -> player.setReady(ready));
		boolean allReady = players.size() == CAPACITY
				&& players.stream().allMatch(player -> player.isReady() && player.isConnected());
		if (!allReady) {
			return false;
		}
		if (status == RoomStatus.FINISHED) {
			players.forEach(player -> player.setColor(player.getColor().opposite()));
		}
		start(now);
		return true;
	}

	private void start(Instant now) {
		status = RoomStatus.PLAYING;
		winner = null;
		finishReason = null;
		board = new Board();
		turn = Color.BLACK;
		turnDeadline = now.plus(TURN_LIMIT);
		players.forEach(player -> player.setReady(false));
	}

	private void finish(Color winner, GameOverReason reason) {
		status = RoomStatus.FINISHED;
		this.winner = winner;
		finishReason = reason;
		turnDeadline = null;
	}

	private void resetToWaiting() {
		status = RoomStatus.WAITING;
		winner = null;
		finishReason = null;
		board = new Board();
		players.forEach(player -> {
			player.setReady(false);
			player.setColor(Color.BLACK);
		});
	}

	public synchronized MoveResult move(String sessionId, int x, int y, Instant now) {
		Optional<Player> found = findPlayer(sessionId);
		if (found.isEmpty() || status != RoomStatus.PLAYING) {
			return MoveResult.rejected(MoveResult.Outcome.NOT_PLAYING);
		}
		Color color = found.get().getColor();
		if (color != turn || isTurnExpired(now)) {
			return MoveResult.rejected(MoveResult.Outcome.NOT_YOUR_TURN);
		}
		Board.Placement placement = board.place(x, y, color);
		if (placement == Board.Placement.OUT_OF_BOARD) {
			return MoveResult.rejected(MoveResult.Outcome.OUT_OF_BOARD);
		}
		if (placement == Board.Placement.OCCUPIED) {
			return MoveResult.rejected(MoveResult.Outcome.OCCUPIED);
		}
		Move move = new Move(x, y, color);
		if (board.isFiveInARow(x, y)) {
			finish(color, GameOverReason.FIVE_IN_A_ROW);
			return MoveResult.moved(move, true);
		}
		passTurn(now);
		return MoveResult.moved(move, false);
	}

	public synchronized Optional<Color> skipTimedOutTurn(Instant now) {
		if (status != RoomStatus.PLAYING || !isTurnExpired(now)) {
			return Optional.empty();
		}
		Color skipped = turn;
		passTurn(now);
		return Optional.of(skipped);
	}

	public synchronized Optional<Color> resign(String sessionId) {
		Optional<Player> found = findPlayer(sessionId);
		if (found.isEmpty() || status != RoomStatus.PLAYING) {
			return Optional.empty();
		}
		Color winner = found.get().getColor().opposite();
		finish(winner, GameOverReason.RESIGNED);
		return Optional.of(winner);
	}

	private boolean isTurnExpired(Instant now) {
		return !now.isBefore(turnDeadline.plus(TURN_GRACE));
	}

	private void passTurn(Instant now) {
		turn = turn.opposite();
		turnDeadline = now.plus(TURN_LIMIT);
	}

	public synchronized boolean closeIfEmptyFor(Duration grace, Instant now) {
		if (emptySince == null || now.isBefore(emptySince.plus(grace))) {
			return false;
		}
		closed = true;
		return true;
	}

	public synchronized Optional<Player> findPlayer(String sessionId) {
		return players.stream().filter(player -> player.is(sessionId)).findFirst();
	}

	private boolean hasColor(Color color) {
		return players.stream().anyMatch(player -> player.getColor() == color);
	}
}
