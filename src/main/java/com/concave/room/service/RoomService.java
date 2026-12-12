package com.concave.room.service;

import com.concave.global.error.BusinessException;
import com.concave.global.error.ErrorCode;
import com.concave.room.domain.Room;
import com.concave.room.dto.RoomResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
public class RoomService {

	private static final String ID_CHARS = "abcdefghijkmnpqrstuvwxyz23456789";
	private static final int ID_LENGTH = 8;
	static final Duration EMPTY_ROOM_GRACE = Duration.ofSeconds(30);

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

	@Scheduled(fixedDelay = 10_000)
	public void removeEmptyRooms() {
		rooms.values().removeIf(room -> {
			boolean removed = room.closeIfEmptyFor(EMPTY_ROOM_GRACE, clock.instant());
			if (removed) {
				log.info("빈 방 삭제 room={}", room.getId());
			}
			return removed;
		});
	}

	public RoomResponse findById(String id) {
		return RoomResponse.from(getRoom(id));
	}

	public Collection<Room> rooms() {
		return Collections.unmodifiableCollection(rooms.values());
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
