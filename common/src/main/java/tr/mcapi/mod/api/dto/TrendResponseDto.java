package tr.mcapi.mod.api.dto;

import java.util.List;

/** Body of {@code GET /trends}. The meta object has the same shape as the saved-servers meta. */
public record TrendResponseDto(Boolean success, List<TrendServerDto> data, SavedServersMetaDto meta) {
}
