package com.concave.room.domain;

import org.junit.jupiter.api.Test;
import org.springframework.web.socket.WebSocketSession;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

class RoomTest {

	Room room = new Room("room", Instant.now());

	@Test
	void join_먼저_들어온_사람이_흑이다() {
		room.join(session("a"));
		room.join(session("b"));

		assertThat(room.colorOf(room.findPlayer("a").orElseThrow())).isEqualTo(Color.BLACK);
		assertThat(room.colorOf(room.findPlayer("b").orElseThrow())).isEqualTo(Color.WHITE);
	}

	@Test
	void join_세_번째는_들어올_수_없다() {
		room.join(session("a"));
		room.join(session("b"));

		assertThat(room.join(session("c"))).isFalse();
		assertThat(room.getPlayerCount()).isEqualTo(2);
	}

	@Test
	void ready_한_명만_준비하면_시작하지_않는다() {
		room.join(session("a"));
		room.join(session("b"));

		assertThat(room.ready("a", true)).isFalse();
		assertThat(room.getStatus()).isEqualTo(RoomStatus.WAITING);
	}

	@Test
	void ready_둘_다_준비하면_시작한다() {
		room.join(session("a"));
		room.join(session("b"));
		room.ready("a", true);

		assertThat(room.ready("b", true)).isTrue();
		assertThat(room.getStatus()).isEqualTo(RoomStatus.PLAYING);
	}

	@Test
	void ready_혼자서는_시작하지_않는다() {
		room.join(session("a"));

		assertThat(room.ready("a", true)).isFalse();
	}

	@Test
	void ready_준비를_취소할_수_있다() {
		room.join(session("a"));
		room.join(session("b"));
		room.ready("a", true);
		room.ready("a", false);

		assertThat(room.ready("b", true)).isFalse();
	}

	@Test
	void leave_흑이_나가면_남은_사람이_흑이_되고_준비가_풀린다() {
		room.join(session("a"));
		room.join(session("b"));
		room.ready("b", true);

		assertThat(room.leave("a")).contains(Color.BLACK);

		Player remaining = room.findPlayer("b").orElseThrow();
		assertThat(room.colorOf(remaining)).isEqualTo(Color.BLACK);
		assertThat(remaining.isReady()).isFalse();
	}

	@Test
	void leave_시작한_뒤에는_새로_들어올_수_없다() {
		room.join(session("a"));
		room.join(session("b"));
		room.ready("a", true);
		room.ready("b", true);
		room.leave("b");

		assertThat(room.join(session("c"))).isFalse();
	}

	@Test
	void leave_방에_없는_세션이면_비어_있다() {
		room.join(session("a"));

		assertThat(room.leave("c")).isEmpty();
	}

	private WebSocketSession session(String id) {
		WebSocketSession session = mock(WebSocketSession.class);
		given(session.getId()).willReturn(id);
		return session;
	}
}
