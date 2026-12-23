package com.concave.room.domain;

import org.junit.jupiter.api.Test;
import org.springframework.web.socket.WebSocketSession;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

class RoomTest {

	static final Instant NOW = Instant.parse("2026-12-12T12:00:00Z");
	static final Duration GRACE = Duration.ofSeconds(30);

	Room room = new Room("room", NOW);

	@Test
	void join_먼저_들어온_사람이_흑이다() {
		assertThat(room.join("p1", session("a")).player().getColor()).isEqualTo(Color.BLACK);
		assertThat(room.join("p2", session("b")).player().getColor()).isEqualTo(Color.WHITE);
	}

	@Test
	void join_세_번째는_들어올_수_없다() {
		room.join("p1", session("a"));
		room.join("p2", session("b"));

		assertThat(room.join("p3", session("c")).outcome()).isEqualTo(JoinResult.Outcome.FULL);
		assertThat(room.getPlayerCount()).isEqualTo(2);
	}

	@Test
	void join_연결이_끊긴_자리도_비어_있지_않다() {
		room.join("p1", session("a"));
		room.join("p2", session("b"));
		room.disconnect("b", NOW);

		assertThat(room.join("p3", session("c")).outcome()).isEqualTo(JoinResult.Outcome.FULL);
	}

	@Test
	void join_같은_playerId로_다시_들어오면_자리와_준비가_유지된다() {
		room.join("p1", session("a"));
		room.join("p2", session("b"));
		room.ready("b", true, NOW);
		room.disconnect("b", NOW);

		JoinResult result = room.join("p2", session("b2"));

		assertThat(result.outcome()).isEqualTo(JoinResult.Outcome.RECONNECTED);
		assertThat(result.player().getColor()).isEqualTo(Color.WHITE);
		assertThat(result.player().isReady()).isTrue();
		assertThat(result.player().isConnected()).isTrue();
		assertThat(room.getPlayerCount()).isEqualTo(2);
	}

	@Test
	void join_대국_중에도_같은_playerId는_다시_들어올_수_있다() {
		startGame();
		room.disconnect("a", NOW);

		JoinResult result = room.join("p1", session("a2"));

		assertThat(result.outcome()).isEqualTo(JoinResult.Outcome.RECONNECTED);
		assertThat(result.player().getColor()).isEqualTo(Color.BLACK);
		assertThat(room.getStatus()).isEqualTo(RoomStatus.PLAYING);
	}

	@Test
	void join_연결이_살아_있는데_같은_playerId가_오면_이전_연결을_밀어낸다() {
		WebSocketSession old = session("a");
		room.join("p1", old);

		JoinResult result = room.join("p1", session("a2"));

		assertThat(result.outcome()).isEqualTo(JoinResult.Outcome.REPLACED);
		assertThat(result.replacedSession()).isSameAs(old);
		assertThat(room.findPlayer("a2")).isPresent();
		assertThat(room.findPlayer("a")).isEmpty();
	}

	@Test
	void disconnect_재접속_뒤_옛_연결의_종료는_무시한다() {
		room.join("p1", session("a"));
		room.disconnect("a", NOW);
		room.join("p1", session("a2"));

		assertThat(room.disconnect("a", NOW)).isEmpty();
		assertThat(room.findPlayer("a2").orElseThrow().isConnected()).isTrue();
	}

	@Test
	void ready_둘_다_준비하면_시작한다() {
		room.join("p1", session("a"));
		room.join("p2", session("b"));
		room.ready("a", true, NOW);

		assertThat(room.ready("b", true, NOW)).isTrue();
		assertThat(room.getStatus()).isEqualTo(RoomStatus.PLAYING);
	}

	@Test
	void ready_한_명만_준비하면_시작하지_않는다() {
		room.join("p1", session("a"));
		room.join("p2", session("b"));

		assertThat(room.ready("a", true, NOW)).isFalse();
		assertThat(room.getStatus()).isEqualTo(RoomStatus.WAITING);
	}

	@Test
	void ready_준비를_취소할_수_있다() {
		room.join("p1", session("a"));
		room.join("p2", session("b"));
		room.ready("a", true, NOW);
		room.ready("a", false, NOW);

		assertThat(room.ready("b", true, NOW)).isFalse();
	}

	@Test
	void ready_상대가_끊겨_있으면_준비돼_있어도_시작하지_않는다() {
		room.join("p1", session("a"));
		room.join("p2", session("b"));
		room.ready("b", true, NOW);
		room.disconnect("b", NOW);

		assertThat(room.ready("a", true, NOW)).isFalse();
		assertThat(room.getStatus()).isEqualTo(RoomStatus.WAITING);
	}

	@Test
	void expireDisconnected_유예_시간_전에는_자리를_지우지_않는다() {
		room.join("p1", session("a"));
		room.disconnect("a", NOW);

		assertThat(room.expireDisconnected(GRACE, NOW.plusSeconds(29)).isEmpty()).isTrue();
		assertThat(room.getPlayerCount()).isEqualTo(1);
	}

	@Test
	void expireDisconnected_대기_중_흑이_나가면_남은_사람이_흑이_되고_준비가_풀린다() {
		room.join("p1", session("a"));
		room.join("p2", session("b"));
		room.ready("b", true, NOW);
		room.disconnect("a", NOW);

		Departure departure = room.expireDisconnected(GRACE, NOW.plusSeconds(30));

		assertThat(departure.leftColors()).containsExactly(Color.BLACK);
		assertThat(departure.winner()).isEmpty();
		Player remaining = room.findPlayer("b").orElseThrow();
		assertThat(remaining.getColor()).isEqualTo(Color.BLACK);
		assertThat(remaining.isReady()).isFalse();
		assertThat(room.getStatus()).isEqualTo(RoomStatus.WAITING);
	}

	@Test
	void expireDisconnected_대국_중이면_남은_사람의_기권승으로_끝난다() {
		startGame();
		room.disconnect("a", NOW);

		Departure departure = room.expireDisconnected(GRACE, NOW.plusSeconds(30));

		assertThat(departure.leftColors()).containsExactly(Color.BLACK);
		assertThat(departure.winner()).contains(Color.WHITE);
		assertThat(room.getStatus()).isEqualTo(RoomStatus.FINISHED);
		assertThat(room.getWinner()).contains(Color.WHITE);
		assertThat(room.findPlayer("b").orElseThrow().getColor()).isEqualTo(Color.WHITE);
	}

	@Test
	void expireDisconnected_기권으로_끝난_방의_빈_자리에는_새_상대가_들어와_대기방이_된다() {
		startGame();
		room.disconnect("b", NOW);
		room.expireDisconnected(GRACE, NOW.plusSeconds(30));

		assertThat(room.join("p3", session("c")).outcome()).isEqualTo(JoinResult.Outcome.JOINED);
		assertThat(room.getStatus()).isEqualTo(RoomStatus.WAITING);
	}

	@Test
	void join_대국이_끝나도_두_자리가_차_있으면_들어올_수_없다() {
		finishGameWithBlackWin();

		assertThat(room.join("p3", session("c")).outcome()).isEqualTo(JoinResult.Outcome.FULL);
	}

	@Test
	void leave_대기_중에_나가면_바로_자리가_비고_남은_사람이_흑이_된다() {
		room.join("p1", session("a"));
		room.join("p2", session("b"));
		room.ready("b", true, NOW);

		Departure departure = room.leave("a", NOW);

		assertThat(departure.leftColors()).containsExactly(Color.BLACK);
		assertThat(room.getPlayerCount()).isEqualTo(1);
		Player remaining = room.findPlayer("b").orElseThrow();
		assertThat(remaining.getColor()).isEqualTo(Color.BLACK);
		assertThat(remaining.isReady()).isFalse();
	}

	@Test
	void leave_대국_중에_나가면_바로_상대의_기권승이다() {
		startGame();

		Departure departure = room.leave("b", NOW);

		assertThat(departure.winner()).contains(Color.BLACK);
		assertThat(room.getStatus()).isEqualTo(RoomStatus.FINISHED);
		assertThat(room.getWinner()).contains(Color.BLACK);
	}

	@Test
	void leave_나간_사람은_같은_playerId로_돌아와도_새로_입장한다() {
		room.join("p1", session("a"));
		room.leave("a", NOW);

		assertThat(room.join("p1", session("a2")).outcome()).isEqualTo(JoinResult.Outcome.JOINED);
	}

	@Test
	void leave_마지막_사람이_나가면_그때부터_방_유예_시간을_센다() {
		room.join("p1", session("a"));
		room.leave("a", NOW.plusSeconds(100));

		assertThat(room.closeIfEmptyFor(GRACE, NOW.plusSeconds(129))).isFalse();
		assertThat(room.closeIfEmptyFor(GRACE, NOW.plusSeconds(130))).isTrue();
	}

	@Test
	void closeIfEmptyFor_아무도_안_들어온_방은_유예_시간이_지나면_닫힌다() {
		assertThat(room.closeIfEmptyFor(GRACE, NOW.plusSeconds(29))).isFalse();
		assertThat(room.closeIfEmptyFor(GRACE, NOW.plusSeconds(30))).isTrue();
		assertThat(room.isClosed()).isTrue();
	}

	@Test
	void closeIfEmptyFor_끊긴_자리가_남아_있으면_닫히지_않는다() {
		room.join("p1", session("a"));
		room.disconnect("a", NOW);

		assertThat(room.closeIfEmptyFor(GRACE, NOW.plusSeconds(3600))).isFalse();
	}

	@Test
	void closeIfEmptyFor_마지막_자리가_만료된_시점부터_유예_시간을_센다() {
		room.join("p1", session("a"));
		room.disconnect("a", NOW);
		room.expireDisconnected(GRACE, NOW.plusSeconds(30));

		assertThat(room.closeIfEmptyFor(GRACE, NOW.plusSeconds(59))).isFalse();
		assertThat(room.closeIfEmptyFor(GRACE, NOW.plusSeconds(60))).isTrue();
	}

	@Test
	void join_닫힌_방에는_들어올_수_없다() {
		room.closeIfEmptyFor(GRACE, NOW.plusSeconds(30));

		assertThat(room.join("p1", session("a")).outcome()).isEqualTo(JoinResult.Outcome.CLOSED);
	}

	@Test
	void move_대국_전에는_둘_수_없다() {
		room.join("p1", session("a"));
		room.join("p2", session("b"));

		assertThat(room.move("a", 7, 7, NOW).outcome()).isEqualTo(MoveResult.Outcome.NOT_PLAYING);
		assertThat(room.getTurn()).isEmpty();
	}

	@Test
	void move_흑이_먼저_두고_차례가_번갈아_넘어간다() {
		startGame();
		assertThat(room.getTurn()).contains(Color.BLACK);

		MoveResult result = room.move("a", 7, 7, NOW);

		assertThat(result.isMoved()).isTrue();
		assertThat(result.move()).isEqualTo(new Move(7, 7, Color.BLACK));
		assertThat(result.won()).isFalse();
		assertThat(room.getTurn()).contains(Color.WHITE);

		room.move("b", 8, 8, NOW);
		assertThat(room.getTurn()).contains(Color.BLACK);
		assertThat(room.getMoves()).containsExactly(new Move(7, 7, Color.BLACK), new Move(8, 8, Color.WHITE));
	}

	@Test
	void move_내_차례가_아니면_거절되고_판이_그대로다() {
		startGame();

		assertThat(room.move("b", 7, 7, NOW).outcome()).isEqualTo(MoveResult.Outcome.NOT_YOUR_TURN);
		assertThat(room.getMoves()).isEmpty();
		assertThat(room.getTurn()).contains(Color.BLACK);
	}

	@Test
	void move_돌이_있는_칸이나_판_밖이면_거절되고_차례가_그대로다() {
		startGame();
		room.move("a", 7, 7, NOW);

		assertThat(room.move("b", 7, 7, NOW).outcome()).isEqualTo(MoveResult.Outcome.OCCUPIED);
		assertThat(room.move("b", 15, 0, NOW).outcome()).isEqualTo(MoveResult.Outcome.OUT_OF_BOARD);
		assertThat(room.getTurn()).contains(Color.WHITE);
	}

	@Test
	void move_다섯을_이으면_대국이_끝나고_승자가_정해진다() {
		startGame();
		for (int i = 0; i < 4; i++) {
			room.move("a", i, 0, NOW);
			room.move("b", i, 1, NOW);
		}

		MoveResult result = room.move("a", 4, 0, NOW);

		assertThat(result.won()).isTrue();
		assertThat(room.getStatus()).isEqualTo(RoomStatus.FINISHED);
		assertThat(room.getWinner()).contains(Color.BLACK);
		assertThat(room.getTurn()).isEmpty();
		assertThat(room.move("b", 4, 1, NOW).outcome()).isEqualTo(MoveResult.Outcome.NOT_PLAYING);
	}

	@Test
	void move_재접속해도_같은_자리로_이어서_둔다() {
		startGame();
		room.move("a", 7, 7, NOW);
		room.disconnect("b", NOW);
		room.join("p2", session("b2"));

		assertThat(room.move("b2", 8, 8, NOW).isMoved()).isTrue();
		assertThat(room.getMoves()).hasSize(2);
	}

	@Test
	void ready_대국이_시작되면_준비가_풀린다() {
		startGame();

		assertThat(room.getPlayers()).noneMatch(Player::isReady);
	}

	@Test
	void ready_대국이_끝난_뒤_한_명만_누르면_시작하지_않는다() {
		finishGameWithBlackWin();

		assertThat(room.ready("a", true, NOW)).isFalse();
		assertThat(room.getStatus()).isEqualTo(RoomStatus.FINISHED);
		assertThat(room.findPlayer("a").orElseThrow().isReady()).isTrue();
	}

	@Test
	void ready_대국이_끝난_뒤_둘_다_누르면_흑백을_바꿔_새_판을_시작한다() {
		finishGameWithBlackWin();

		room.ready("a", true, NOW);
		boolean started = room.ready("b", true, NOW);

		assertThat(started).isTrue();
		assertThat(room.getStatus()).isEqualTo(RoomStatus.PLAYING);
		assertThat(room.getWinner()).isEmpty();
		assertThat(room.getMoves()).isEmpty();
		assertThat(room.getTurn()).contains(Color.BLACK);
		assertThat(room.findPlayer("a").orElseThrow().getColor()).isEqualTo(Color.WHITE);
		assertThat(room.findPlayer("b").orElseThrow().getColor()).isEqualTo(Color.BLACK);
		assertThat(room.move("b", 7, 7, NOW).isMoved()).isTrue();
	}

	@Test
	void ready_대국_중에는_무시된다() {
		startGame();

		assertThat(room.ready("a", true, NOW)).isFalse();
		assertThat(room.findPlayer("a").orElseThrow().isReady()).isFalse();
	}

	@Test
	void leave_대국이_끝난_뒤_나가면_남은_사람의_다시_하기가_풀린다() {
		finishGameWithBlackWin();
		room.ready("a", true, NOW);

		room.leave("b", NOW);

		assertThat(room.getStatus()).isEqualTo(RoomStatus.FINISHED);
		assertThat(room.findPlayer("a").orElseThrow().isReady()).isFalse();
	}

	@Test
	void join_대국이_끝나고_빈_자리에_새_사람이_오면_대기방으로_돌아간다() {
		finishGameWithBlackWin();
		room.leave("a", NOW);

		JoinResult result = room.join("p3", session("c"));

		assertThat(result.outcome()).isEqualTo(JoinResult.Outcome.JOINED);
		assertThat(result.player().getColor()).isEqualTo(Color.WHITE);
		assertThat(room.findPlayer("b").orElseThrow().getColor()).isEqualTo(Color.BLACK);
		assertThat(room.getStatus()).isEqualTo(RoomStatus.WAITING);
		assertThat(room.getWinner()).isEmpty();
		assertThat(room.getMoves()).isEmpty();
	}

	@Test
	void turn_시작하면_흑_차례로_30초가_주어진다() {
		startGame();

		assertThat(room.getTurnRemaining(NOW)).contains(Duration.ofSeconds(30));
		assertThat(room.getTurnRemaining(NOW.plusSeconds(10))).contains(Duration.ofSeconds(20));
	}

	@Test
	void turn_30초_안에_두지_않으면_상대_차례로_넘어간다() {
		startGame();

		Instant expiredAt = NOW.plusMillis(30_300);
		assertThat(room.skipTimedOutTurn(NOW.plusMillis(30_299))).isEmpty();
		assertThat(room.skipTimedOutTurn(expiredAt)).contains(Color.BLACK);
		assertThat(room.getTurn()).contains(Color.WHITE);
		assertThat(room.getTurnRemaining(expiredAt)).contains(Duration.ofSeconds(30));
		assertThat(room.getMoves()).isEmpty();
	}

	@Test
	void turn_돌을_두면_상대에게_새_30초가_주어진다() {
		startGame();

		room.move("a", 7, 7, NOW.plusSeconds(25));

		assertThat(room.getTurnRemaining(NOW.plusSeconds(25))).contains(Duration.ofSeconds(30));
		assertThat(room.skipTimedOutTurn(NOW.plusSeconds(54))).isEmpty();
	}

	@Test
	void turn_마감_직후_유예_안에_도착한_수는_받는다() {
		startGame();

		assertThat(room.getTurnRemaining(NOW.plusMillis(30_299))).contains(Duration.ZERO);
		assertThat(room.move("a", 7, 7, NOW.plusMillis(30_299)).isMoved()).isTrue();
		assertThat(room.getTurn()).contains(Color.WHITE);
	}

	@Test
	void turn_유예까지_지난_뒤_도착한_수는_거절된다() {
		startGame();

		assertThat(room.move("a", 7, 7, NOW.plusMillis(30_300)).outcome()).isEqualTo(MoveResult.Outcome.NOT_YOUR_TURN);
		assertThat(room.getMoves()).isEmpty();
	}

	@Test
	void turn_대국이_끝나면_시간이_흐르지_않는다() {
		finishGameWithBlackWin();

		assertThat(room.getTurnRemaining(NOW)).isEmpty();
		assertThat(room.skipTimedOutTurn(NOW.plusSeconds(60))).isEmpty();
	}

	@Test
	void resign_기권하면_상대가_이기고_방에_남는다() {
		startGame();

		assertThat(room.resign("a")).contains(Color.WHITE);
		assertThat(room.getStatus()).isEqualTo(RoomStatus.FINISHED);
		assertThat(room.getWinner()).contains(Color.WHITE);
		assertThat(room.getFinishReason()).contains(GameOverReason.RESIGNED);
		assertThat(room.getPlayerCount()).isEqualTo(2);
	}

	@Test
	void resign_대국_중이_아니면_무시된다() {
		room.join("p1", session("a"));

		assertThat(room.resign("a")).isEmpty();
		assertThat(room.getStatus()).isEqualTo(RoomStatus.WAITING);
	}

	@Test
	void finishReason_끝난_이유가_남고_다시_시작하면_지워진다() {
		finishGameWithBlackWin();
		assertThat(room.getFinishReason()).contains(GameOverReason.FIVE_IN_A_ROW);

		room.ready("a", true, NOW);
		room.ready("b", true, NOW);

		assertThat(room.getFinishReason()).isEmpty();
	}

	@Test
	void finishReason_대국_중_퇴장은_상대_퇴장이다() {
		startGame();

		room.leave("b", NOW);

		assertThat(room.getFinishReason()).contains(GameOverReason.OPPONENT_LEFT);
	}

	private void finishGameWithBlackWin() {
		startGame();
		for (int i = 0; i < 4; i++) {
			room.move("a", i, 0, NOW);
			room.move("b", i, 1, NOW);
		}
		room.move("a", 4, 0, NOW);
	}

	private void startGame() {
		room.join("p1", session("a"));
		room.join("p2", session("b"));
		room.ready("a", true, NOW);
		room.ready("b", true, NOW);
	}

	private WebSocketSession session(String id) {
		WebSocketSession session = mock(WebSocketSession.class);
		given(session.getId()).willReturn(id);
		return session;
	}
}
