package com.concave.game.message;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum GameError {

	INVALID_MESSAGE("메시지 형식이 올바르지 않습니다."),
	INVALID_CHAT("채팅은 1~200자로 입력하세요.");

	private final String message;
}
