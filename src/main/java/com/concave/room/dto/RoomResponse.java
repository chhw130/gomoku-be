package com.concave.room.dto;

import com.concave.room.domain.Room;
import com.concave.room.domain.RoomStatus;
import io.swagger.v3.oas.annotations.media.Schema;

public record RoomResponse(
		@Schema(description = "방 id. 초대 링크 /rooms/{id}에 쓴다", example = "k3n9x2ab")
		String id,
		@Schema(description = "방 상태", example = "WAITING")
		RoomStatus status,
		@Schema(description = "접속한 플레이어 수 (0~2)", example = "1")
		int playerCount
) {

	public static RoomResponse from(Room room) {
		return new RoomResponse(room.getId(), room.getStatus(), room.getPlayerCount());
	}
}
