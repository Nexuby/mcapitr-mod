package tr.mcapi.mod.domain.model;

/**
 * Server availability as reported by MCAPI.TR.
 * STALE means the last successful observation is being reused while an outage is not confirmed
 * (status endpoint) or the snapshot is older than 24 hours (discovery endpoint).
 */
public enum Availability {
	ONLINE,
	STALE,
	OFFLINE,
	UNKNOWN
}