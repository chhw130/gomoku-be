package com.concave.room.controller;

import com.concave.global.common.ApiResult;
import com.concave.room.dto.RoomResponse;
import com.concave.room.service.RoomService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "방", description = "대국 방 생성·조회")
@RestController
@RequestMapping("/api/rooms")
@RequiredArgsConstructor
public class RoomController {

	private final RoomService roomService;

	@Operation(summary = "방 만들기", description = "응답의 id로 초대 링크(/rooms/{id})를 만든다")
	@ApiResponse(responseCode = "201", description = "생성 성공")
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public ApiResult<RoomResponse> create() {
		return ApiResult.of("방 생성 성공", roomService.create());
	}

	@Operation(summary = "방 조회", description = "초대 링크로 들어왔을 때 방이 있는지 확인한다")
	@ApiResponse(responseCode = "200", description = "조회 성공")
	@ApiResponse(responseCode = "404", description = "없는 방")
	@GetMapping("/{id}")
	public ApiResult<RoomResponse> findById(@Parameter(description = "방 id", example = "k3n9x2ab") @PathVariable String id) {
		return ApiResult.of("조회 성공", roomService.findById(id));
	}
}
