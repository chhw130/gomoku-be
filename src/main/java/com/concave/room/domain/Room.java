package com.concave.room.domain;

import lombok.Getter;
import org.springframework.web.socket.WebSocketSession;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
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

	public synchronized int getPlayerCount() {
		return players.size();
	}

	public synchronized List<Player> getPlayers() {
		return List.copyOf(players);
	}

	public synchronized boolean join(WebSocketSession session) {
		if (closed || status != RoomStatus.WAITING || players.size() >= CAPACITY) {
			return false;
		}
		players.add(new Player(session));
		emptySince = null;
		return true;
	}

	public synchronized Optional<Color> leave(String sessionId, Instant now) {
		Optional<Player> leaving = findPlayer(sessionId);
		if (leaving.isEmpty()) {
			return Optional.empty();
		}
		Color color = colorOf(leaving.get());
		players.remove(leaving.get());
		if (players.isEmpty()) {
			emptySince = now;
		}
		if (status == RoomStatus.WAITING) {
			players.forEach(player -> player.setReady(false));
		}
		return Optional.of(color);
	}

	public synchronized boolean ready(String sessionId, boolean ready) {
		if (status != RoomStatus.WAITING) {
			return false;
		}
		findPlayer(sessionId).ifPresent(player -> player.setReady(ready));
		if (players.size() == CAPACITY && players.stream().allMatch(Player::isReady)) {
			status = RoomStatus.PLAYING;
			return true;
		}
		return false;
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

	public synchronized Color colorOf(Player player) {
		return players.indexOf(player) == 0 ? Color.BLACK : Color.WHITE;
	}
}
