package tr.mcapi.mod.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ServerAddressTest {
	@Test
	void parsesHostnameWithDefaultPort() throws Exception {
		ServerAddress address = ServerAddress.parse("  Play.Example.NET ");
		assertEquals("play.example.net", address.host());
		assertEquals(ServerAddress.Kind.HOSTNAME, address.kind());
		assertEquals(25565, address.port());
		assertEquals("play.example.net", address.toDisplayString());
	}

	@Test
	void parsesHostnameWithPortAndTrailingDot() throws Exception {
		ServerAddress address = ServerAddress.parse("mc.example.com.:25570");
		assertEquals("mc.example.com", address.host());
		assertEquals(25570, address.port());
		assertEquals("mc.example.com:25570", address.toApiAddress(25565));
		assertEquals("mc.example.com:25570", address.toDisplayString());
	}

	@Test
	void parsesPublicIpv4() throws Exception {
		ServerAddress address = ServerAddress.parse("8.8.8.8:19132");
		assertEquals(ServerAddress.Kind.IPV4, address.kind());
		assertEquals("8.8.8.8", address.host());
		assertEquals("8.8.8.8", address.toApiAddress(19132));
	}

	@Test
	void parsesBracketedIpv6WithPort() throws Exception {
		ServerAddress address = ServerAddress.parse("[2606:4700::1001]:25565");
		assertEquals(ServerAddress.Kind.IPV6, address.kind());
		assertEquals("2606:4700::1001", address.host());
		assertEquals("[2606:4700::1001]", address.toApiAddress(25565));
		assertEquals("[2606:4700::1001]:25566", ServerAddress.parse("[2606:4700::1001]:25566").toApiAddress(25565));
	}

	@Test
	void convertsInternationalizedHostnames() throws Exception {
		ServerAddress address = ServerAddress.parse("bücher.example");
		assertEquals("xn--bcher-kva.example", address.host());
	}

	@Test
	void buildsFromDiscoveryHostAndPort() throws Exception {
		ServerAddress address = ServerAddress.of("buzz.akumamc.net", 25565);
		assertEquals("buzz.akumamc.net", address.toApiAddress(25565));
		ServerAddress v6 = ServerAddress.of("2606:4700::1001", 19132);
		assertEquals(ServerAddress.Kind.IPV6, v6.kind());
		assertEquals("[2606:4700::1001]", v6.toApiAddress(19132));
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "   "})
	void rejectsEmpty(String input) {
		InvalidServerAddressException e = assertThrows(InvalidServerAddressException.class, () -> ServerAddress.parse(input));
		assertEquals(InvalidServerAddressException.Reason.EMPTY, e.reason());
	}

	@ParameterizedTest
	@ValueSource(strings = {"host:0", "host:65536", "host:", "host:12a", "host:-1", "host:123456"})
	void rejectsInvalidPorts(String input) {
		InvalidServerAddressException e = assertThrows(InvalidServerAddressException.class, () -> ServerAddress.parse(input));
		assertEquals(InvalidServerAddressException.Reason.INVALID_PORT, e.reason());
	}

	@ParameterizedTest
	@ValueSource(strings = {"bad host", "-start.example", "end-.example", "a..b", "exa$mple.com", "1.2.3", "256.1.1.1",
			"01.2.3.4", "example.123", "2001:db8::1", "[2001:db8::1", "[zz::1]", "[2001:db8::1]x", "host/path",
			"[.:]"})
	void rejectsInvalidHosts(String input) {
		InvalidServerAddressException e = assertThrows(InvalidServerAddressException.class, () -> ServerAddress.parse(input));
		assertEquals(InvalidServerAddressException.Reason.INVALID_HOST, e.reason());
	}

	@ParameterizedTest
	@ValueSource(strings = {"127.0.0.1", "10.1.2.3", "172.16.0.1", "192.168.1.10:25565", "169.254.1.1", "0.0.0.0",
			"100.64.0.1", "224.0.0.1", "255.255.255.255", "[::1]", "[fe80::1]", "[fd00::1]", "[::ffff:10.0.0.1]",
			"localhost", "server.local", "mc.lan", "box.internal", "printer.home.arpa", "a.localhost"})
	void rejectsNonPublicTargets(String input) {
		InvalidServerAddressException e = assertThrows(InvalidServerAddressException.class, () -> ServerAddress.parse(input));
		assertEquals(InvalidServerAddressException.Reason.PRIVATE_TARGET, e.reason());
	}

	@Test
	void rejectsOverlongInput() {
		String label = "a".repeat(63);
		String host = String.join(".", label, label, label, label) + ".com"; // 259 characters
		InvalidServerAddressException e = assertThrows(InvalidServerAddressException.class, () -> ServerAddress.parse(host));
		assertEquals(InvalidServerAddressException.Reason.TOO_LONG, e.reason());
		InvalidServerAddressException e2 = assertThrows(InvalidServerAddressException.class,
				() -> ServerAddress.parse("x".repeat(400)));
		assertEquals(InvalidServerAddressException.Reason.TOO_LONG, e2.reason());
	}
}
