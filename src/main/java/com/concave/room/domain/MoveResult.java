package com.concave.room.domain;

public record MoveResult(Outcome outcome, Move move, boolean won) {

	public enum Outcome {
		MOVED,
		NOT_PLAYING,
		NOT_YOUR_TURN,
		OUT_OF_BOARD,
		OCCUPIED
	}

	public boolean isMoved() {
		return outcome == Outcome.MOVED;
	}

	static MoveResult moved(Move move, boolean won) {
		return new MoveResult(Outcome.MOVED, move, won);
	}

	static MoveResult rejected(Outcome outcome) {
		return new MoveResult(outcome, null, false);
	}
}
