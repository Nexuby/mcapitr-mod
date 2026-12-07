package tr.mcapi.mod.api.dto;

import java.util.List;

import com.google.gson.annotations.SerializedName;

/** Body of {@code GET /servers} ({@code SavedServersResponse}). */
public record SavedServersResponseDto(
		@SerializedName("success") Boolean success,
		@SerializedName("data") List<SavedServerDto> data,
		@SerializedName("meta") SavedServersMetaDto meta
) {
}