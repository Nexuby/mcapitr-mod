package tr.mcapi.mod.api.dto;

import com.google.gson.annotations.SerializedName;

/** One entry of {@code data.transitions}. */
public record HistoryTransitionDto(
		@SerializedName("timestamp") String timestamp,
		@SerializedName("online") Boolean online
) {
}