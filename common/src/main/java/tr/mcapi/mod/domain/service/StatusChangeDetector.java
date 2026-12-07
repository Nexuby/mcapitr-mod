package tr.mcapi.mod.domain.service;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import tr.mcapi.mod.domain.model.Availability;

/**
 * Decides when a watched favorite deserves a notification. Pure logic, no I/O.
 *
 * <ul>
 *   <li>The first fresh answer for a server only sets the baseline; nothing is announced for it.</li>
 *   <li>API failures, stale (stale-if-error) answers and STALE/UNKNOWN results are ignored and do not change the
 *       baseline, so an outage of MCAPI.TR never looks like the server going offline.</li>
 *   <li>A change is announced at most once per {@link #COOLDOWN} for the same server; a change inside the cooldown
 *       still updates the baseline, so a server that flaps is not announced again when the cooldown ends.</li>
 * </ul>
 *
 * <p>Whether the server is offline is decided by MCAPI.TR (it confirms with repeated probes before it reports
 * offline); the mod does not add its own guess. Not thread-safe; used on the client thread.
 */
public final class StatusChangeDetector {
	public static final Duration COOLDOWN = Duration.ofMinutes(10);

	public enum Change { CAME_ONLINE, WENT_OFFLINE }

	private record State(Availability availability, Instant lastNotifiedAt) {
	}

	private final Map<String, State> states = new HashMap<>();

	/**
	 * Records one answer and returns the change to announce, if any.
	 *
	 * @param fresh false for stale cached values or anything that did not come from a successful API answer
	 */
	public Optional<Change> observe(String key, Availability availability, boolean fresh, Instant now) {
		Objects.requireNonNull(key, "key");
		Objects.requireNonNull(now, "now");
		if (!fresh || (availability != Availability.ONLINE && availability != Availability.OFFLINE)) {
			return Optional.empty();
		}
		State previous = states.get(key);
		if (previous == null) {
			states.put(key, new State(availability, null));
			return Optional.empty();
		}
		if (previous.availability() == availability) {
			return Optional.empty();
		}
		boolean coolingDown = previous.lastNotifiedAt() != null
				&& Duration.between(previous.lastNotifiedAt(), now).compareTo(COOLDOWN) < 0;
		if (coolingDown) {
			states.put(key, new State(availability, previous.lastNotifiedAt()));
			return Optional.empty();
		}
		states.put(key, new State(availability, now));
		return Optional.of(availability == Availability.ONLINE ? Change.CAME_ONLINE : Change.WENT_OFFLINE);
	}

	/** Forgets servers that are no longer watched, so re-adding one starts from a new baseline. */
	public void retain(Set<String> keys) {
		states.keySet().retainAll(keys);
	}

	public void clear() {
		states.clear();
	}
}
