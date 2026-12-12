package com.concave.room.service;

import com.concave.global.error.BusinessException;
import com.concave.global.error.ErrorCode;
import com.concave.room.domain.RoomStatus;
import com.concave.room.dto.RoomResponse;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RoomServiceTest {

	MutableClock clock = new MutableClock(Instant.parse("2026-12-12T12:00:00Z"));
	RoomService roomService = new RoomService(clock);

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

	@Test
	void removeEmptyRooms_유예_시간이_지난_빈_방을_지운다() {
		RoomResponse room = roomService.create();

		clock.advance(RoomService.EMPTY_ROOM_GRACE.minusSeconds(1));
		roomService.removeEmptyRooms();
		assertThat(roomService.find(room.id())).isPresent();

		clock.advance(Duration.ofSeconds(1));
		roomService.removeEmptyRooms();
		assertThat(roomService.find(room.id())).isEmpty();
	}

	static class MutableClock extends Clock {

		private Instant now;

		MutableClock(Instant now) {
			this.now = now;
		}

		void advance(Duration duration) {
			now = now.plus(duration);
		}

		@Override
		public Instant instant() {
			return now;
		}

		@Override
		public ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}
	}
}
