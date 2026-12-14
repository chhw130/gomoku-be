package com.concave.room.domain;

import java.util.ArrayList;
import java.util.List;

public class Board {

	public static final int SIZE = 15;
	static final int WIN_LENGTH = 5;

	private static final int[][] DIRECTIONS = {{1, 0}, {0, 1}, {1, 1}, {1, -1}};

	private final Color[][] cells = new Color[SIZE][SIZE];
	private final List<Move> moves = new ArrayList<>();

	public Placement place(int x, int y, Color color) {
		if (!isInside(x, y)) {
			return Placement.OUT_OF_BOARD;
		}
		if (cells[y][x] != null) {
			return Placement.OCCUPIED;
		}
		cells[y][x] = color;
		moves.add(new Move(x, y, color));
		return Placement.PLACED;
	}

	public boolean isFiveInARow(int x, int y) {
		if (!isInside(x, y) || cells[y][x] == null) {
			return false;
		}
		for (int[] direction : DIRECTIONS) {
			int dx = direction[0];
			int dy = direction[1];
			int count = 1 + count(x, y, dx, dy) + count(x, y, -dx, -dy);
			if (count >= WIN_LENGTH) {
				return true;
			}
		}
		return false;
	}

	public List<Move> getMoves() {
		return List.copyOf(moves);
	}

	private int count(int x, int y, int dx, int dy) {
		Color color = cells[y][x];
		int count = 0;
		int nx = x + dx;
		int ny = y + dy;
		while (isInside(nx, ny) && cells[ny][nx] == color) {
			count++;
			nx += dx;
			ny += dy;
		}
		return count;
	}

	private boolean isInside(int x, int y) {
		return x >= 0 && x < SIZE && y >= 0 && y < SIZE;
	}

	public enum Placement {
		PLACED,
		OUT_OF_BOARD,
		OCCUPIED
	}
}
