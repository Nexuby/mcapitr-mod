package tr.mcapi.mod.api.dto;

import com.google.gson.annotations.SerializedName;

/** Body of {@code GET /history/{address}}. */
public record HistoryResponseDto(
		@SerializedName("success") Boolean success,
		@SerializedName("data") HistoryDataDto data
) {
}