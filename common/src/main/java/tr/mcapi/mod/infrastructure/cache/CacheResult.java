package tr.mcapi.mod.infrastructure.cache;

import java.time.Instant;

/**
 * A cached value. {@code stale} is true when the value is older than its TTL and was returned because a fresh
 * load failed (stale-if-error). {@code storedAt} is when the value was loaded.
 */
public record CacheResult<V>(V value, boolean stale, Instant storedAt) {
}
