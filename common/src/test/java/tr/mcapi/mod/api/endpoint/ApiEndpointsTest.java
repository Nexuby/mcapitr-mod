package tr.mcapi.mod.api.endpoint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.URI;

import org.junit.jupiter.api.Test;

import tr.mcapi.mod.config.ApiClientSettings;
import tr.mcapi.mod.domain.model.Edition;
import tr.mcapi.mod.domain.model.HistoryPeriod;
import tr.mcapi.mod.validation.ServerAddress;

class ApiEndpointsTest {
	private final ApiEndpoints endpoints = new ApiEndpoints(ApiClientSettings.PRODUCTION_BASE_URI);

	@Test
	void serversUsesNumberedPagination() {
		URI uri = endpoints.servers(2, 25, ApiEndpoints.ServerSort.PLAYERS);
		assertEquals("https://mcapi.tr/api/v1/servers?limit=25&page=2&sort=players", uri.toString());
	}

	@Test
	void serversValidatesBounds() {
		assertThrows(IllegalArgumentException.class, () -> endpoints.servers(0, 25, ApiEndpoints.ServerSort.ID));
		assertThrows(IllegalArgumentException.class, () -> endpoints.servers(1, 0, ApiEndpoints.ServerSort.ID));
		assertThrows(IllegalArgumentException.class, () -> endpoints.servers(1, 101, ApiEndpoints.ServerSort.ID));
	}

	@Test
	void iconAsksForTheJavaAddress() throws Exception {
		assertEquals("https://mcapi.tr/api/v1/icon/dynamic?server=mc.hypixel.net",
				endpoints.icon(ServerAddress.parse("mc.hypixel.net:25565")).toString());
		assertEquals("https://mcapi.tr/api/v1/icon/dynamic?server=play.example.net:25570",
				endpoints.icon(ServerAddress.parse("play.example.net:25570")).toString());
	}

	@Test
	void statusOmitsDefaultPortAndSetsEdition() throws Exception {
		assertEquals("https://mcapi.tr/api/v1/status/mc.hypixel.net?edition=java",
				endpoints.status(ServerAddress.parse("mc.hypixel.net:25565"), Edition.JAVA).toString());
		assertEquals("https://mcapi.tr/api/v1/status/play.example.net",
				endpoints.status(ServerAddress.parse("play.example.net"), Edition.UNKNOWN).toString());
		assertEquals("https://mcapi.tr/api/v1/status/geo.example.net?edition=bedrock",
				endpoints.status(ServerAddress.parse("geo.example.net:19132"), Edition.BEDROCK).toString());
		assertEquals("https://mcapi.tr/api/v1/status/geo.example.net:25565?edition=bedrock",
				endpoints.status(ServerAddress.parse("geo.example.net:25565"), Edition.BEDROCK).toString());
	}

	@Test
	void statusEncodesIpv6Brackets() throws Exception {
		URI uri = endpoints.status(ServerAddress.parse("[2606:4700::1001]:25566"), Edition.JAVA);
		assertEquals("https://mcapi.tr/api/v1/status/%5B2606:4700::1001%5D:25566?edition=java", uri.toString());
		assertEquals("/api/v1/status/[2606:4700::1001]:25566", uri.getPath());
	}

	@Test
	void historyUsesPeriodAndBedrockFlag() throws Exception {
		ServerAddress address = ServerAddress.parse("buzz.akumamc.net");
		assertEquals("https://mcapi.tr/api/v1/history/buzz.akumamc.net?period=24h",
				endpoints.history(address, Edition.JAVA, HistoryPeriod.DAY).toString());
		assertEquals("https://mcapi.tr/api/v1/history/buzz.akumamc.net:25565?period=7d&bedrock=true",
				endpoints.history(address, Edition.BEDROCK, HistoryPeriod.WEEK).toString());
	}

	@Test
	void encodesEverythingOutsideUnreservedAndColon() {
		assertEquals("a-b.c_d~e:f", ApiEndpoints.encodePathSegment("a-b.c_d~e:f"));
		assertEquals("%2F%3F%23%20%25%C3%BC", ApiEndpoints.encodePathSegment("/?# %ü"));
	}

	@Test
	void settingsRejectForeignBaseUris() {
		ApiClientSettings production = ApiClientSettings.production();
		assertThrows(IllegalArgumentException.class, () -> production.withBaseUri(URI.create("https://api.mcapi.tr/api/v1")));
		assertThrows(IllegalArgumentException.class, () -> production.withBaseUri(URI.create("https://evil.example/api/v1")));
		assertThrows(IllegalArgumentException.class, () -> production.withBaseUri(URI.create("http://localhost:8080/api/v1")));
		assertEquals(URI.create("http://127.0.0.1:8080/api/v1"),
				production.withBaseUri(URI.create("http://127.0.0.1:8080/api/v1")).baseUri());
	}

	@Test
	void trendsStatsAndDiagnostics() throws Exception {
		assertEquals("https://mcapi.tr/api/v1/trends?limit=25&page=3", endpoints.trends(3, 25).toString());
		assertThrows(IllegalArgumentException.class, () -> endpoints.trends(0, 25));
		assertThrows(IllegalArgumentException.class, () -> endpoints.trends(1, ApiEndpoints.TRENDS_MAX_LIMIT + 1));
		assertEquals("https://mcapi.tr/api/v1/stats", endpoints.stats().toString());
		assertEquals("https://mcapi.tr/api/v1/diagnostics/play.example.net?edition=java",
				endpoints.diagnostics(ServerAddress.parse("play.example.net:25565"), Edition.UNKNOWN).toString());
		assertEquals("https://mcapi.tr/api/v1/diagnostics/pe.example.net?edition=bedrock",
				endpoints.diagnostics(ServerAddress.parse("pe.example.net:19132"), Edition.BEDROCK).toString());
	}
}
