package tr.mcapi.mod.api.dto;

import com.google.gson.annotations.SerializedName;

/** {@code ErrorResponse} schema. */
public record ErrorResponseDto(
		@SerializedName("status") String status,
		@SerializedName("error") String error,
		@SerializedName("message") String message,
		@SerializedName("reason_code") String reasonCode
) {
}