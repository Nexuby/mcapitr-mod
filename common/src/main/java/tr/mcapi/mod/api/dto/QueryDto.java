package tr.mcapi.mod.api.dto;

import com.google.gson.annotations.SerializedName;

/** {@code Query} schema: resolved host, port and query mode. */
public record QueryDto(
		@SerializedName("host") String host,
		@SerializedName("port") Integer port,
		@SerializedName("legacy") Boolean legacy,
		@SerializedName("bedrock") Boolean bedrock,
		@SerializedName("edition") String edition
) {
}