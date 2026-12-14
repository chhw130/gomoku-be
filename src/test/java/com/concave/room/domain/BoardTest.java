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

	@Test
	void isFiveInARow_가로_다섯은_승리다() {
		placeLine(Color.BLACK, 3, 7, 1, 0, 5);

		assertThat(board.isFiveInARow(7, 7)).isTrue();
	}

	@Test
	void isFiveInARow_세로_다섯은_승리다() {
		placeLine(Color.WHITE, 7, 3, 0, 1, 5);

		assertThat(board.isFiveInARow(7, 7)).isTrue();
	}

	@Test
	void isFiveInARow_오른쪽_아래_대각선_다섯은_승리다() {
		placeLine(Color.BLACK, 3, 3, 1, 1, 5);

		assertThat(board.isFiveInARow(5, 5)).isTrue();
	}

	@Test
	void isFiveInARow_오른쪽_위_대각선_다섯은_승리다() {
		placeLine(Color.BLACK, 3, 11, 1, -1, 5);

		assertThat(board.isFiveInARow(7, 7)).isTrue();
	}

	@Test
	void isFiveInARow_가운데에_마지막_돌을_넣어도_양쪽을_합쳐_센다() {
		board.place(3, 7, Color.BLACK);
		board.place(4, 7, Color.BLACK);
		board.place(6, 7, Color.BLACK);
		board.place(7, 7, Color.BLACK);
		assertThat(board.isFiveInARow(4, 7)).isFalse();

		board.place(5, 7, Color.BLACK);

		assertThat(board.isFiveInARow(5, 7)).isTrue();
	}

	@Test
	void isFiveInARow_네_개는_승리가_아니다() {
		placeLine(Color.BLACK, 3, 7, 1, 0, 4);
		placeLine(Color.BLACK, 0, 0, 0, 1, 4);
		placeLine(Color.BLACK, 10, 0, 1, 1, 4);

		assertThat(board.isFiveInARow(6, 7)).isFalse();
		assertThat(board.isFiveInARow(0, 3)).isFalse();
		assertThat(board.isFiveInARow(13, 3)).isFalse();
	}

	@Test
	void isFiveInARow_상대_돌이_끼면_이어지지_않는다() {
		board.place(5, 7, Color.WHITE);
		placeLine(Color.BLACK, 3, 7, 1, 0, 2);
		placeLine(Color.BLACK, 6, 7, 1, 0, 4);

		assertThat(board.isFiveInARow(4, 7)).isFalse();
		assertThat(board.isFiveInARow(7, 7)).isFalse();
	}

	@Test
	void isFiveInARow_여섯_개_이상도_승리다() {
		placeLine(Color.WHITE, 2, 7, 1, 0, 6);

		assertThat(board.isFiveInARow(4, 7)).isTrue();
	}

	@Test
	void isFiveInARow_판_가장자리에서도_센다() {
		placeLine(Color.BLACK, 10, 14, 1, 0, 5);

		assertThat(board.isFiveInARow(14, 14)).isTrue();
	}

	@Test
	void isFiveInARow_빈_칸이나_판_밖은_승리가_아니다() {
		assertThat(board.isFiveInARow(7, 7)).isFalse();
		assertThat(board.isFiveInARow(-1, 15)).isFalse();
	}

	private void placeLine(Color color, int x, int y, int dx, int dy, int length) {
		for (int i = 0; i < length; i++) {
			board.place(x + dx * i, y + dy * i, color);
		}
	}
}
