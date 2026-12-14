package com.concave.game.message;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum GameError {

	INVALID_MESSAGE("메시지 형식이 올바르지 않습니다."),
	INVALID_CHAT("채팅은 1~200자로 입력하세요."),
	NOT_PLAYING("대국 중이 아닙니다."),
	NOT_YOUR_TURN("상대 차례입니다."),
	OUT_OF_BOARD("판 밖에는 둘 수 없습니다."),
	OCCUPIED("이미 돌이 있는 자리입니다.");

	private final String message;
}
