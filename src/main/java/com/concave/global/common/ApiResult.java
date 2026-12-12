package com.concave.global.common;

public record ApiResult<T>(String message, T data) {

	public static <T> ApiResult<T> of(String message, T data) {
		return new ApiResult<>(message, data);
	}
}
