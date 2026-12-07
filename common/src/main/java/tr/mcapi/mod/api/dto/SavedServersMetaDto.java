package tr.mcapi.mod.api.dto;

import com.google.gson.annotations.SerializedName;

/** {@code SavedServersResponse.meta}. */
public record SavedServersMetaDto(
		@SerializedName("limit") Integer limit,
		@SerializedName("hasNext") Boolean hasNext,
		@SerializedName("nextCursor") String nextCursor,
		@SerializedName("page") Integer page,
		@SerializedName("nextPage") Integer nextPage,
		@SerializedName("as_of") String asOf,
		@SerializedName("sort") String sort
) {
}