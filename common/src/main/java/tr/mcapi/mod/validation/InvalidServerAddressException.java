package tr.mcapi.mod.validation;

/**
 * Thrown when user- or API-provided text is not a server address the mod is willing to send to MCAPI.TR.
 */
public final class InvalidServerAddressException extends Exception {
	public enum Reason {
		EMPTY,
		TOO_LONG,
		INVALID_HOST,
		INVALID_PORT,
		/** Loopback, private, link-local or otherwise non-public target. Never sent to the external API. */
		PRIVATE_TARGET
	}

	private final Reason reason;

	public InvalidServerAddressException(Reason reason, String message) {
		super(message);
		this.reason = reason;
	}

	public Reason reason() {
		return reason;
	}
}
