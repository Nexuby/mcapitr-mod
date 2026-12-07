package tr.mcapi.mod.api.dto;

import com.google.gson.annotations.SerializedName;

/** {@code ServerStatus.version}. */
public record VersionDto(
		@SerializedName("name") String name,
		@SerializedName("protocol") Integer protocol
) {
}