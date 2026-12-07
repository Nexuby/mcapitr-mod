package tr.mcapi.mod.validation;

import java.net.IDN;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * A validated, public Minecraft server address (hostname, IPv4 or IPv6 literal, optional port).
 *
 * <p>Parsing never performs DNS lookups. IP literals in loopback, private, link-local, CGNAT, multicast or
 * unspecified ranges and local-only hostnames are rejected with {@link InvalidServerAddressException.Reason#PRIVATE_TARGET}
 * so that they are never sent to the external API. Resolving public hostnames to private IPs is not detected here.
 */
public record ServerAddress(String host, Kind kind, int port) {
	public enum Kind { HOSTNAME, IPV4, IPV6 }

	public static final int DEFAULT_JAVA_PORT = 25565;
	public static final int DEFAULT_BEDROCK_PORT = 19132;

	private static final int MAX_INPUT_LENGTH = 300;
	private static final int MAX_HOSTNAME_LENGTH = 253;
	private static final int MAX_LABEL_LENGTH = 63;
	private static final List<String> LOCAL_SUFFIXES = List.of(
			".localhost", ".local", ".lan", ".internal", ".home.arpa", ".localdomain");

	public ServerAddress {
		Objects.requireNonNull(host, "host");
		Objects.requireNonNull(kind, "kind");
		if (port < 1 || port > 65535) {
			throw new IllegalArgumentException("port out of range: " + port);
		}
	}

	/** Parses {@code host}, {@code host:port}, {@code [ipv6]} or {@code [ipv6]:port}. */
	public static ServerAddress parse(String input) throws InvalidServerAddressException {
		if (input == null || input.isBlank()) {
			throw new InvalidServerAddressException(InvalidServerAddressException.Reason.EMPTY, "address is empty");
		}
		String text = input.strip();
		if (text.length() > MAX_INPUT_LENGTH) {
			throw new InvalidServerAddressException(InvalidServerAddressException.Reason.TOO_LONG, "address is too long");
		}
		String hostPart;
		String portPart = null;
		if (text.startsWith("[")) {
			int close = text.indexOf(']');
			if (close < 0) {
				throw invalidHost("missing closing bracket");
			}
			hostPart = text.substring(1, close);
			String rest = text.substring(close + 1);
			if (!rest.isEmpty()) {
				if (!rest.startsWith(":")) {
					throw invalidHost("unexpected text after IPv6 literal");
				}
				portPart = rest.substring(1);
			}
			return of(hostPart, Kind.IPV6, portPart);
		}
		int firstColon = text.indexOf(':');
		if (firstColon >= 0) {
			if (text.indexOf(':', firstColon + 1) >= 0) {
				throw invalidHost("IPv6 literals must be written in brackets");
			}
			hostPart = text.substring(0, firstColon);
			portPart = text.substring(firstColon + 1);
		} else {
			hostPart = text;
		}
		return of(hostPart, null, portPart);
	}

	/** Builds an address from a separate host and port, as returned by the discovery endpoint. */
	public static ServerAddress of(String host, int port) throws InvalidServerAddressException {
		if (host == null || host.isBlank()) {
			throw new InvalidServerAddressException(InvalidServerAddressException.Reason.EMPTY, "host is empty");
		}
		String h = host.strip();
		Kind kind = null;
		if (h.startsWith("[") && h.endsWith("]")) {
			h = h.substring(1, h.length() - 1);
			kind = Kind.IPV6;
		} else if (h.indexOf(':') >= 0) {
			kind = Kind.IPV6;
		}
		return of(h, kind, Integer.toString(port));
	}

	private static ServerAddress of(String rawHost, Kind forcedKind, String portPart) throws InvalidServerAddressException {
		int port = portPart == null ? DEFAULT_JAVA_PORT : parsePort(portPart);
		if (forcedKind == Kind.IPV6) {
			InetAddress address = parseIpv6Literal(rawHost);
			rejectNonPublic(address);
			String normalized = address instanceof Inet4Address ? address.getHostAddress() : rawHost.toLowerCase(Locale.ROOT);
			Kind kind = address instanceof Inet4Address ? Kind.IPV4 : Kind.IPV6;
			return new ServerAddress(normalized, kind, port);
		}
		String host = rawHost.strip().toLowerCase(Locale.ROOT);
		if (host.endsWith(".")) {
			host = host.substring(0, host.length() - 1);
		}
		if (host.isEmpty()) {
			throw new InvalidServerAddressException(InvalidServerAddressException.Reason.EMPTY, "host is empty");
		}
		if (isAllDigitsAndDots(host)) {
			byte[] octets = parseIpv4(host);
			InetAddress address;
			try {
				address = InetAddress.getByAddress(octets);
			} catch (UnknownHostException e) {
				throw invalidHost("invalid IPv4 address");
			}
			rejectNonPublic(address);
			return new ServerAddress(address.getHostAddress(), Kind.IPV4, port);
		}
		String ascii;
		try {
			ascii = IDN.toASCII(host).toLowerCase(Locale.ROOT);
		} catch (IllegalArgumentException e) {
			throw invalidHost("invalid internationalized hostname");
		}
		validateHostname(ascii);
		if (ascii.equals("localhost") || LOCAL_SUFFIXES.stream().anyMatch(ascii::endsWith)) {
			throw new InvalidServerAddressException(InvalidServerAddressException.Reason.PRIVATE_TARGET, "local-only hostname");
		}
		return new ServerAddress(ascii, Kind.HOSTNAME, port);
	}

	private static int parsePort(String text) throws InvalidServerAddressException {
		if (text.isEmpty() || text.length() > 5) {
			throw new InvalidServerAddressException(InvalidServerAddressException.Reason.INVALID_PORT, "invalid port");
		}
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (c < '0' || c > '9') {
				throw new InvalidServerAddressException(InvalidServerAddressException.Reason.INVALID_PORT, "invalid port");
			}
		}
		int port = Integer.parseInt(text);
		if (port < 1 || port > 65535) {
			throw new InvalidServerAddressException(InvalidServerAddressException.Reason.INVALID_PORT, "port out of range");
		}
		return port;
	}

	private static boolean isAllDigitsAndDots(String host) {
		for (int i = 0; i < host.length(); i++) {
			char c = host.charAt(i);
			if ((c < '0' || c > '9') && c != '.') {
				return false;
			}
		}
		return true;
	}

	private static byte[] parseIpv4(String host) throws InvalidServerAddressException {
		String[] parts = host.split("\\.", -1);
		if (parts.length != 4) {
			throw invalidHost("invalid IPv4 address");
		}
		byte[] octets = new byte[4];
		for (int i = 0; i < 4; i++) {
			String part = parts[i];
			if (part.isEmpty() || part.length() > 3 || (part.length() > 1 && part.charAt(0) == '0')) {
				throw invalidHost("invalid IPv4 address");
			}
			int value = Integer.parseInt(part);
			if (value > 255) {
				throw invalidHost("invalid IPv4 address");
			}
			octets[i] = (byte) value;
		}
		return octets;
	}

	private static InetAddress parseIpv6Literal(String host) throws InvalidServerAddressException {
		if (host.isEmpty() || host.length() > 45 || host.indexOf(':') < 0
				|| (Character.digit(host.charAt(0), 16) < 0 && host.charAt(0) != ':')) {
			throw invalidHost("invalid IPv6 address");
		}
		for (int i = 0; i < host.length(); i++) {
			char c = host.charAt(i);
			boolean allowed = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F') || c == ':' || c == '.';
			if (!allowed) {
				throw invalidHost("invalid IPv6 address");
			}
		}
		try {
			// A string made only of hex digits, colons and dots that contains a colon is parsed as a literal;
			// InetAddress does not perform a DNS lookup for it.
			return InetAddress.getByName(host);
		} catch (UnknownHostException e) {
			throw invalidHost("invalid IPv6 address");
		}
	}

	private static void validateHostname(String host) throws InvalidServerAddressException {
		if (host.length() > MAX_HOSTNAME_LENGTH) {
			throw new InvalidServerAddressException(InvalidServerAddressException.Reason.TOO_LONG, "hostname is too long");
		}
		String[] labels = host.split("\\.", -1);
		for (String label : labels) {
			if (label.isEmpty() || label.length() > MAX_LABEL_LENGTH) {
				throw invalidHost("invalid hostname label");
			}
			if (label.charAt(0) == '-' || label.charAt(label.length() - 1) == '-') {
				throw invalidHost("hostname label starts or ends with '-'");
			}
			for (int i = 0; i < label.length(); i++) {
				char c = label.charAt(i);
				boolean allowed = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '-' || c == '_';
				if (!allowed) {
					throw invalidHost("invalid character in hostname");
				}
			}
		}
		String last = labels[labels.length - 1];
		if (isAllDigitsAndDots(last)) {
			throw invalidHost("top-level label cannot be numeric");
		}
	}

	private static void rejectNonPublic(InetAddress address) throws InvalidServerAddressException {
		if (!isPublic(address)) {
			throw new InvalidServerAddressException(InvalidServerAddressException.Reason.PRIVATE_TARGET, "non-public IP address");
		}
	}

	static boolean isPublic(InetAddress address) {
		if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
				|| address.isSiteLocalAddress() || address.isMulticastAddress()) {
			return false;
		}
		byte[] b = address.getAddress();
		if (address instanceof Inet4Address) {
			int first = b[0] & 0xFF;
			int second = b[1] & 0xFF;
			if (first == 0) {
				return false; // 0.0.0.0/8 "this network"
			}
			if (first == 100 && second >= 64 && second <= 127) {
				return false; // 100.64.0.0/10 carrier-grade NAT
			}
			if (first == 198 && (second == 18 || second == 19)) {
				return false; // 198.18.0.0/15 benchmarking
			}
			return first < 240; // 240.0.0.0/4 reserved and 255.255.255.255 broadcast
		}
		if (address instanceof Inet6Address) {
			int first = b[0] & 0xFF;
			return (first & 0xFE) != 0xFC; // fc00::/7 unique local addresses
		}
		return false;
	}

	/** Address text for an MCAPI.TR path segment: the port is omitted when it is the edition's default. */
	public String toApiAddress(int defaultPort) {
		String hostText = kind == Kind.IPV6 ? "[" + host + "]" : host;
		return port == defaultPort ? hostText : hostText + ":" + port;
	}

	/** Address text as shown to the player. */
	public String toDisplayString() {
		String hostText = kind == Kind.IPV6 ? "[" + host + "]" : host;
		return port == DEFAULT_JAVA_PORT ? hostText : hostText + ":" + port;
	}

	private static InvalidServerAddressException invalidHost(String message) {
		return new InvalidServerAddressException(InvalidServerAddressException.Reason.INVALID_HOST, message);
	}
}
