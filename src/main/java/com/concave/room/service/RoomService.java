package com.concave.room.service;

import com.concave.global.error.BusinessException;
import com.concave.global.error.ErrorCode;
import com.concave.room.domain.Room;
import com.concave.room.dto.RoomResponse;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class RoomService {

	private static final String ID_CHARS = "abcdefghijkmnpqrstuvwxyz23456789";
	private static final int ID_LENGTH = 8;

	private final Map<String, Room> rooms = new ConcurrentHashMap<>();
	private final SecureRandom random = new SecureRandom();
	private final Clock clock;

	public RoomService(Clock clock) {
		this.clock = clock;
	}

	public RoomResponse create() {
		Room room;
		do {
			room = new Room(newId(), clock.instant());
		} while (rooms.putIfAbsent(room.getId(), room) != null);
		return RoomResponse.from(room);
	}

	public RoomResponse findById(String id) {
		return RoomResponse.from(getRoom(id));
	}

	public Optional<Room> find(String id) {
		return Optional.ofNullable(rooms.get(id));
	}

	public Room getRoom(String id) {
		return find(id).orElseThrow(() -> new BusinessException(ErrorCode.ROOM_NOT_FOUND, "id=" + id));
	}

	private String newId() {
		StringBuilder sb = new StringBuilder(ID_LENGTH);
		for (int i = 0; i < ID_LENGTH; i++) {
			sb.append(ID_CHARS.charAt(random.nextInt(ID_CHARS.length())));
		}
		return sb.toString();
	}
}
