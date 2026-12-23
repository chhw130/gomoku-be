package com.concave.game.service;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class GameScheduler {

	private final SeatService seatService;
	private final GameService gameService;

	@Scheduled(fixedDelay = 5_000)
	public void expireDisconnectedPlayers() {
		seatService.expireDisconnectedPlayers();
	}

	@Scheduled(fixedDelay = 250)
	public void skipTimedOutTurns() {
		gameService.skipTimedOutTurns();
	}
}
