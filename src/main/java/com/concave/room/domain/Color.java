package com.concave.room.domain;

public enum Color {
	BLACK,
	WHITE;

	public Color opposite() {
		return this == BLACK ? WHITE : BLACK;
	}
}
