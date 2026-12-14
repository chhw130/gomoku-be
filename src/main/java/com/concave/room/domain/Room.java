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
			status = RoomStatus.FINISHED;
			newWinner = players.stream().findFirst().map(Player::getColor);
			winner = newWinner.orElse(null);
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

	public synchronized boolean ready(String sessionId, boolean ready) {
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
		start();
		return true;
	}

	private void start() {
		status = RoomStatus.PLAYING;
		winner = null;
		board = new Board();
		turn = Color.BLACK;
		players.forEach(player -> player.setReady(false));
	}

	private void resetToWaiting() {
		status = RoomStatus.WAITING;
		winner = null;
		board = new Board();
		players.forEach(player -> {
			player.setReady(false);
			player.setColor(Color.BLACK);
		});
	}

	public synchronized MoveResult move(String sessionId, int x, int y) {
		Optional<Player> found = findPlayer(sessionId);
		if (found.isEmpty() || status != RoomStatus.PLAYING) {
			return MoveResult.rejected(MoveResult.Outcome.NOT_PLAYING);
		}
		Color color = found.get().getColor();
		if (color != turn) {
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
			status = RoomStatus.FINISHED;
			winner = color;
			return MoveResult.moved(move, true);
		}
		turn = color.opposite();
		return MoveResult.moved(move, false);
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
