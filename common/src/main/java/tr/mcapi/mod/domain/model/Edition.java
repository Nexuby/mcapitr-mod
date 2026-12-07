package tr.mcapi.mod.domain.model;

import java.util.Locale;

import tr.mcapi.mod.validation.ServerAddress;

/** Minecraft edition as confirmed by MCAPI.TR. */
public enum Edition {
	JAVA,
	BEDROCK,
	/** The API did not report a confirmed edition. Requests use the API default (Java). */
	UNKNOWN;

	public static Edition fromApi(String value) {
		if (value == null) {
			return UNKNOWN;
		}
		return switch (value.toLowerCase(Locale.ROOT)) {
			case "java" -> JAVA;
			case "bedrock" -> BEDROCK;
			default -> UNKNOWN;
		};
	}

	public int defaultPort() {
		return this == BEDROCK ? ServerAddress.DEFAULT_BEDROCK_PORT : ServerAddress.DEFAULT_JAVA_PORT;
	}
}