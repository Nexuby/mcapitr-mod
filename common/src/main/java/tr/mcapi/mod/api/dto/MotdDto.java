package tr.mcapi.mod.api.dto;

import java.util.List;

import com.google.gson.annotations.SerializedName;

/** {@code Motd} schema. Only the formatting-free forms are read; {@code html} is never rendered. */
public record MotdDto(
		@SerializedName("clean") String clean,
		@SerializedName("clean_lines") List<String> cleanLines
) {
}