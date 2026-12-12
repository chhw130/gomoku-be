package com.concave.room.domain;

import java.util.List;
import java.util.Optional;

public record Expiry(List<Color> leftColors, Optional<Color> winner) {

	static final Expiry NONE = new Expiry(List.of(), Optional.empty());

	public boolean isEmpty() {
		return leftColors.isEmpty();
	}
}
