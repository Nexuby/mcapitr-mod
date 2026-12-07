package tr.mcapi.mod.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * One connection check made from MCAPI.TR's probe location ({@code GET /diagnostics/{address}}). It does not
 * test the player's own connection, login, whitelist or gameplay.
 */
public record Diagnosis(
		String state,
		String targetHost,
		Integer targetPort,
		Instant checkedAt,
		Double durationMs,
		List<Step> steps,
		boolean serverValid,
		String serverCode,
		Double latencyMs,
		String version,
		Integer playersOnline,
		Integer playersMax
) {
	public enum StepResult { PASSED, WARNING, FAILED, SKIPPED, UNKNOWN }

	/** One step (dns, srv, transport, protocol). {@code detail} is a short, cleaned value such as an IP or port. */
	public record Step(String id, StepResult result, String code, String detail) {
		public Step {
			Objects.requireNonNull(id, "id");
			Objects.requireNonNull(result, "result");
		}
	}

	public Diagnosis {
		steps = steps == null ? List.of() : List.copyOf(steps);
	}
}
