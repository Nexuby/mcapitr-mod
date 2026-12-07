package tr.mcapi.mod.infrastructure.ratelimit;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Non-blocking token bucket. Callers that do not get a token fail fast instead of waiting in a queue.
 * A server-sent {@code Retry-After} can block the bucket until a given instant.
 */
public final class TokenBucketRateLimiter {
	/** Tolerance for floating point refill rounding. */
	private static final double EPSILON = 1e-9;

	private final int capacity;
	private final double tokensPerNano;
	private final Clock clock;

	private double tokens;
	private Instant lastRefill;
	private Instant blockedUntil = Instant.MIN;

	public TokenBucketRateLimiter(int capacity, Duration refillPeriod, Clock clock) {
		if (capacity < 1) {
			throw new IllegalArgumentException("capacity must be positive");
		}
		if (refillPeriod.isZero() || refillPeriod.isNegative()) {
			throw new IllegalArgumentException("refillPeriod must be positive");
		}
		this.capacity = capacity;
		this.tokensPerNano = capacity / (double) refillPeriod.toNanos();
		this.clock = Objects.requireNonNull(clock, "clock");
		this.tokens = capacity;
		this.lastRefill = clock.instant();
	}

	/** Takes one token if available. */
	public synchronized boolean tryAcquire() {
		Instant now = clock.instant();
		if (now.isBefore(blockedUntil)) {
			return false;
		}
		refill(now);
		if (tokens >= 1.0 - EPSILON) {
			tokens = Math.max(0.0, tokens - 1.0);
			return true;
		}
		return false;
	}

	/** Blocks all acquisitions until {@code now + delay}, for example after HTTP 429. */
	public synchronized void blockFor(Duration delay) {
		Instant until = clock.instant().plus(delay.isNegative() ? Duration.ZERO : delay);
		if (until.isAfter(blockedUntil)) {
			blockedUntil = until;
		}
	}

	/** Time until the next token can be taken; zero when one is available now. */
	public synchronized Duration timeUntilAvailable() {
		Instant now = clock.instant();
		refill(now);
		Duration blocked = now.isBefore(blockedUntil) ? Duration.between(now, blockedUntil) : Duration.ZERO;
		Duration refillWait = tokens >= 1.0 - EPSILON ? Duration.ZERO : Duration.ofNanos((long) Math.ceil((1.0 - tokens) / tokensPerNano));
		return blocked.compareTo(refillWait) > 0 ? blocked : refillWait;
	}

	private void refill(Instant now) {
		long elapsed = Duration.between(lastRefill, now).toNanos();
		if (elapsed > 0) {
			tokens = Math.min(capacity, tokens + elapsed * tokensPerNano);
			lastRefill = now;
		}
	}
}
