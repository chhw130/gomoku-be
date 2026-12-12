package com.concave.room.domain;

import lombok.Getter;
import org.springframework.web.socket.WebSocketSession;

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

	public Room(String id, Instant createdAt) {
		this.id = id;
		this.createdAt = createdAt;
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
		if (status != RoomStatus.WAITING || players.size() >= CAPACITY) {
			return false;
		}
		players.add(new Player(session));
		return true;
	}

	public synchronized Optional<Color> leave(String sessionId) {
		Optional<Player> leaving = findPlayer(sessionId);
		if (leaving.isEmpty()) {
			return Optional.empty();
		}
		Color color = colorOf(leaving.get());
		players.remove(leaving.get());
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

	public synchronized Optional<Player> findPlayer(String sessionId) {
		return players.stream().filter(player -> player.is(sessionId)).findFirst();
	}

	public synchronized Color colorOf(Player player) {
		return players.indexOf(player) == 0 ? Color.BLACK : Color.WHITE;
	}
}
