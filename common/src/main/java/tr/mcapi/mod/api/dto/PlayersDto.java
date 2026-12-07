package tr.mcapi.mod.api.dto;

import com.google.gson.annotations.SerializedName;

/** {@code Players} schema. The optional {@code sample} list is intentionally not read. */
public record PlayersDto(
		@SerializedName("online") Integer online,
		@SerializedName("max") Integer max
) {
}