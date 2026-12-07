package tr.mcapi.mod.domain.model;

import java.time.Instant;
import java.util.Objects;

import tr.mcapi.mod.validation.ServerAddress;

/**
 * A server the player saved locally. Nothing about favorites is sent to MCAPI.TR except the address when viewed or,
 * with {@code notifications} set and notifications enabled, when its status is checked in the background.
 */
public record Favorite(ServerAddress address, Edition edition, String label, Instant addedAt, boolean notifications) {
	public static final int MAX_LABEL_LENGTH = 32;

	/** A favorite without status notifications. */
	public Favorite(ServerAddress address, Edition edition, String label, Instant addedAt) {
		this(address, edition, label, addedAt, false);
	}

	public Favorite {
		Objects.requireNonNull(address, "address");
		Objects.requireNonNull(edition, "edition");
		Objects.requireNonNull(addedAt, "addedAt");
		label = label == null || label.isBlank() ? null : label.strip();
		if (label != null && label.length() > MAX_LABEL_LENGTH) {
			label = label.substring(0, MAX_LABEL_LENGTH);
		}
	}

	/** Identity used for duplicate detection: edition plus normalised host and port. */
	public String key() {
		return key(address, edition);
	}

	public static String key(ServerAddress address, Edition edition) {
		Edition effective = edition == Edition.UNKNOWN ? Edition.JAVA : edition;
		return effective.name() + "|" + address.toApiAddress(effective.defaultPort());
	}

	public Favorite withNotifications(boolean value) {
		return new Favorite(address, edition, label, addedAt, value);
	}

	public String displayName() {
		return label != null ? label : address.toDisplayString();
	}
}
