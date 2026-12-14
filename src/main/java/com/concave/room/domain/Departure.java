package com.concave.room.domain;

import java.util.List;
import java.util.Optional;

public record Departure(List<Color> leftColors, Optional<Color> winner) {

	static final Departure NONE = new Departure(List.of(), Optional.empty());

	public boolean isEmpty() {
		return leftColors.isEmpty();
	}
}
