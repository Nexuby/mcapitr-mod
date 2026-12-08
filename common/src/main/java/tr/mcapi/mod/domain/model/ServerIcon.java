package tr.mcapi.mod.domain.model;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

/**
 * A server favicon as advertised by the server and passed on by MCAPI.TR ({@code favicon}, a PNG data URL).
 * Only checked here: the data URL prefix, its size, the PNG signature and the image size from the IHDR header.
 * Decoding the pixels is left to Minecraft, which receives only images that passed these checks.
 */
public final class ServerIcon {
	/** Vanilla favicons are 64x64; anything larger than this is rejected. */
	public static final int MAX_SIDE = 128;
	/** Limit on the base64 text; a 64x64 PNG is normally well under 16 KB. */
	public static final int MAX_DATA_URL_LENGTH = 64 * 1024;
	/** Limit on raw PNG bytes: what {@link #MAX_DATA_URL_LENGTH} base64 characters can hold. */
	public static final int MAX_PNG_BYTES = MAX_DATA_URL_LENGTH / 4 * 3;
	private static final String PREFIX = "data:image/png;base64,";
	private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

	private final byte[] png;
	private final int width;
	private final int height;
	private final String hash;

	private ServerIcon(byte[] png, int width, int height, String hash) {
		this.png = png;
		this.width = width;
		this.height = height;
		this.hash = hash;
	}

	/** Returns the icon, or empty when the value is missing, not a PNG data URL, too large or malformed. */
	public static Optional<ServerIcon> fromDataUrl(String dataUrl) {
		if (dataUrl == null || dataUrl.length() > MAX_DATA_URL_LENGTH || !dataUrl.startsWith(PREFIX)) {
			return Optional.empty();
		}
		byte[] png;
		try {
			png = Base64.getMimeDecoder().decode(dataUrl.substring(PREFIX.length()).getBytes(StandardCharsets.US_ASCII));
		} catch (IllegalArgumentException e) {
			return Optional.empty();
		}
		return fromPng(png);
	}

	/**
	 * Returns the icon for raw PNG bytes (the {@code /icon/dynamic} answer), or empty when they are too large, not a
	 * PNG or the image is larger than {@link #MAX_SIDE}.
	 */
	public static Optional<ServerIcon> fromPng(byte[] bytes) {
		if (bytes == null || bytes.length > MAX_PNG_BYTES) {
			return Optional.empty();
		}
		byte[] png = bytes.clone();
		// Signature (8) + IHDR length (4) + "IHDR" (4) + width (4) + height (4)
		if (png.length < 24 || !Arrays.equals(Arrays.copyOf(png, 8), PNG_SIGNATURE)
				|| png[12] != 'I' || png[13] != 'H' || png[14] != 'D' || png[15] != 'R') {
			return Optional.empty();
		}
		ByteBuffer header = ByteBuffer.wrap(png, 16, 8);
		int width = header.getInt();
		int height = header.getInt();
		if (width < 1 || height < 1 || width > MAX_SIDE || height > MAX_SIDE) {
			return Optional.empty();
		}
		return Optional.of(new ServerIcon(png, width, height, sha256(png).substring(0, 16)));
	}

	/** A copy of the PNG bytes. */
	public byte[] png() {
		return png.clone();
	}

	public int width() {
		return width;
	}

	public int height() {
		return height;
	}

	/** Short content hash, usable in a texture identifier ([0-9a-f] only). */
	public String hash() {
		return hash;
	}

	private static String sha256(byte[] data) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}
}
