package com.concave.room.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BoardTest {

	Board board = new Board();

	@Test
	void place_빈_칸에_두면_수순에_남는다() {
		assertThat(board.place(7, 7, Color.BLACK)).isEqualTo(Board.Placement.PLACED);
		assertThat(board.place(8, 7, Color.WHITE)).isEqualTo(Board.Placement.PLACED);

		assertThat(board.getMoves()).containsExactly(
				new Move(7, 7, Color.BLACK),
				new Move(8, 7, Color.WHITE));
	}

	@Test
	void place_이미_돌이_있는_칸에는_둘_수_없다() {
		board.place(7, 7, Color.BLACK);

		assertThat(board.place(7, 7, Color.WHITE)).isEqualTo(Board.Placement.OCCUPIED);
		assertThat(board.getMoves()).hasSize(1);
	}

	@Test
	void place_판_밖에는_둘_수_없다() {
		assertThat(board.place(-1, 0, Color.BLACK)).isEqualTo(Board.Placement.OUT_OF_BOARD);
		assertThat(board.place(0, 15, Color.BLACK)).isEqualTo(Board.Placement.OUT_OF_BOARD);
		assertThat(board.getMoves()).isEmpty();
	}

	@Test
	void place_네_귀퉁이는_판_안이다() {
		assertThat(board.place(0, 0, Color.BLACK)).isEqualTo(Board.Placement.PLACED);
		assertThat(board.place(14, 0, Color.WHITE)).isEqualTo(Board.Placement.PLACED);
		assertThat(board.place(0, 14, Color.BLACK)).isEqualTo(Board.Placement.PLACED);
		assertThat(board.place(14, 14, Color.WHITE)).isEqualTo(Board.Placement.PLACED);
	}
}
