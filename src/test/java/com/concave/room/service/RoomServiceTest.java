package com.concave.room.service;

import com.concave.global.error.BusinessException;
import com.concave.global.error.ErrorCode;
import com.concave.room.domain.RoomStatus;
import com.concave.room.dto.RoomResponse;
import org.junit.jupiter.api.Test;

import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RoomServiceTest {

	RoomService roomService = new RoomService(Clock.systemDefaultZone());

	@Test
	void create_대기_상태의_빈_방을_만든다() {
		RoomResponse room = roomService.create();

		assertThat(room.id()).hasSize(8);
		assertThat(room.status()).isEqualTo(RoomStatus.WAITING);
		assertThat(room.playerCount()).isZero();
	}

	@Test
	void findById_만든_방을_찾는다() {
		RoomResponse created = roomService.create();

		assertThat(roomService.findById(created.id())).isEqualTo(created);
	}

	@Test
	void findById_없는_id면_ROOM_NOT_FOUND() {
		assertThatThrownBy(() -> roomService.findById("nothing"))
				.isInstanceOf(BusinessException.class)
				.extracting("errorCode")
				.isEqualTo(ErrorCode.ROOM_NOT_FOUND);
	}
}
