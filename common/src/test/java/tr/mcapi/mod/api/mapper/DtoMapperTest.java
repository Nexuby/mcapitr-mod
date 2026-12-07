package tr.mcapi.mod.api.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;

import tr.mcapi.mod.api.client.McapiApiClient;
import tr.mcapi.mod.api.dto.HistoryResponseDto;
import tr.mcapi.mod.api.dto.SavedServersResponseDto;
import tr.mcapi.mod.api.dto.ServerStatusDto;
import tr.mcapi.mod.api.exception.McapiApiException;
import tr.mcapi.mod.domain.model.Availability;
import tr.mcapi.mod.domain.model.DiscoverPage;
import tr.mcapi.mod.domain.model.Edition;
import tr.mcapi.mod.domain.model.HistoryPeriod;
import tr.mcapi.mod.domain.model.ServerHistory;
import tr.mcapi.mod.domain.model.ServerStatus;
import tr.mcapi.mod.domain.model.ServerSummary;

/**
 * Fixtures are hand-written to match the OpenAPI schemas (SavedServersResponse, ServerStatus, history) and the
 * field set observed in a live response on 2026-12-06. They are not copies of production data.
 */
class DtoMapperTest {
	private final Gson gson = new Gson();

	static final String SERVERS_JSON = """
			{"success":true,"data":[
			 {"server_id":"00000000-0000-4000-8000-000000000001","hostname":"play.example.net","port":25565,
			  "address":"play.example.net:25565","edition":"java","status":"online","online":true,"stale":false,
			  "last_snapshot_online":true,"checked_at":"2026-12-06T09:22:03.651Z","observed_at":"2026-12-06T09:22:03.651Z",
			  "players_online":120,"players_max":500,"version":"Paper 26.3","protocol":777,"ping":42,
			  "future_field":{"nested":[1,2,3]}},
			 {"server_id":"00000000-0000-4000-8000-000000000002","hostname":"pe.example.net","port":19132,
			  "address":"pe.example.net:19132","edition":"bedrock","status":"stale","online":null,"stale":true,
			  "last_snapshot_online":true,"checked_at":null,"players_online":null,"players_max":null,"version":null,
			  "protocol":null,"ping":null,"observed_at":null},
			 {"server_id":"00000000-0000-4000-8000-000000000003","hostname":"10.0.0.5","port":25565,"status":"online"},
			 {"server_id":"00000000-0000-4000-8000-000000000004","address":"legacy.example.org:25570","status":"weird",
			  "players_online":-5}
			],"meta":{"limit":25,"page":2,"nextPage":3,"hasNext":true,"nextCursor":"v1.abc","as_of":"2026-12-06T09:31:51.435Z","sort":"players"}}
			""";

	@Test
	void mapsDiscoveryPageAndSkipsUnsafeAddresses() {
		SavedServersResponseDto dto = gson.fromJson(SERVERS_JSON, SavedServersResponseDto.class);
		DiscoverPage page = DtoMapper.toDiscoverPage(dto, 2);

		assertEquals(3, page.servers().size());
		assertEquals(1, page.skippedEntries(), "the private 10.0.0.5 entry is never sent to the API");
		assertEquals(2, page.page());
		assertEquals(3, page.nextPage());
		assertTrue(page.hasNext());
		assertEquals(Instant.parse("2026-12-06T09:31:51.435Z"), page.asOf());

		ServerSummary first = page.servers().get(0);
		assertEquals("play.example.net", first.address().host());
		assertEquals(Edition.JAVA, first.edition());
		assertEquals(Availability.ONLINE, first.availability());
		assertEquals(120, first.playersOnline());
		assertEquals(500, first.playersMax());
		assertEquals("Paper 26.3", first.version());
		assertEquals(42, first.apiPingMs());

		ServerSummary bedrock = page.servers().get(1);
		assertEquals(Edition.BEDROCK, bedrock.edition());
		assertEquals(Availability.STALE, bedrock.availability());
		assertNull(bedrock.playersOnline(), "missing player count stays unknown, not zero");
		assertNull(bedrock.checkedAt());

		ServerSummary legacy = page.servers().get(2);
		assertEquals("legacy.example.org", legacy.address().host());
		assertEquals(25570, legacy.address().port());
		assertEquals(Edition.UNKNOWN, legacy.edition());
		assertEquals(Availability.UNKNOWN, legacy.availability());
		assertNull(legacy.playersOnline(), "negative counts are rejected");
	}

	@Test
	void lastPageHasNoNextPage() {
		String json = """
				{"success":true,"data":[],"meta":{"limit":25,"page":7,"nextPage":null,"hasNext":false}}
				""";
		DiscoverPage page = DtoMapper.toDiscoverPage(gson.fromJson(json, SavedServersResponseDto.class), 7);
		assertTrue(page.servers().isEmpty());
		assertFalse(page.hasNext());
		assertNull(page.nextPage());
	}

	@Test
	void missingDataArrayIsMalformed() {
		SavedServersResponseDto dto = gson.fromJson("{\"success\":true}", SavedServersResponseDto.class);
		McapiApiException e = assertThrows(McapiApiException.class, () -> DtoMapper.toDiscoverPage(dto, 1));
		assertEquals(McapiApiException.Kind.MALFORMED_RESPONSE, e.kind());
	}

	@Test
	void mapsOnlineStatusAndCleansMotd() {
		String json = """
				{"query":{"host":"play.example.net","port":25565,"legacy":false,"bedrock":false,"edition":"java"},
				 "server_id":"00000000-0000-4000-8000-000000000001","online":true,"stale":false,"error":null,
				 "reason_code":null,"observed_at":"2026-12-06T10:00:00.000Z","last_attempt_at":"2026-12-06T10:00:00.000Z",
				 "cache_expires_at":"2026-12-06T10:01:00.000Z","version":{"name":"Paper 26.3","protocol":777},
				 "players":{"online":20,"max":100,"sample":[{"name":"x"}]},
				 "motd":{"raw":"\\u00a7aHello","clean":"Hello\\nWorld","clean_lines":["\\u00a7aHello\\u0007","World",""],"html":"<b>x</b>"},
				 "favicon":"data:image/png;base64,AAAA","roundTripLatency":18.5,"latency_source":"pong"}
				""";
		ServerStatus status = DtoMapper.toServerStatus(new McapiApiClient.StatusResponse(200, gson.fromJson(json, ServerStatusDto.class)));
		assertEquals(Availability.ONLINE, status.availability());
		assertEquals(20, status.playersOnline());
		assertEquals(100, status.playersMax());
		assertEquals("Paper 26.3", status.versionName());
		assertEquals(List.of("Hello", "World"), status.motdLines());
		assertEquals(18.5, status.apiLatencyMs());
		assertEquals("pong", status.latencySource());
		assertNull(status.reasonCode());
	}

	@Test
	void mapsStaleStatus() {
		String json = """
				{"online":true,"stale":true,"reason_code":"TIMEOUT","observed_at":"2026-11-08T12:00:00.000Z",
				 "last_attempt_at":"2026-11-08T12:05:00.000Z","cache_expires_at":"2026-11-08T12:05:15.000Z",
				 "players":{"online":24,"max":100}}
				""";
		ServerStatus status = DtoMapper.toServerStatus(new McapiApiClient.StatusResponse(200, gson.fromJson(json, ServerStatusDto.class)));
		assertEquals(Availability.STALE, status.availability());
		assertEquals(24, status.playersOnline());
		assertEquals("TIMEOUT", status.reasonCode());
		assertEquals(Instant.parse("2026-11-08T12:00:00Z"), status.observedAt());
	}

	@Test
	void mapsOfflineStatusFrom404Body() {
		String json = """
				{"error":"DNS_LOOKUP_FAILED","online":false,"stale":false,"reason_code":"DNS_NO_RECORD","observed_at":null,
				 "last_attempt_at":"2026-11-08T12:00:00.000Z","cache_expires_at":"2026-11-08T12:00:15.000Z"}
				""";
		ServerStatus status = DtoMapper.toServerStatus(new McapiApiClient.StatusResponse(404, gson.fromJson(json, ServerStatusDto.class)));
		assertEquals(Availability.OFFLINE, status.availability());
		assertEquals("DNS_NO_RECORD", status.reasonCode());
		assertNull(status.playersOnline());
		assertNull(status.observedAt());
		assertTrue(status.motdLines().isEmpty());
	}

	static final String HISTORY_JSON = """
			{"success":true,"data":{"server_id":"00000000-0000-4000-8000-000000000001","address":"play.example.net",
			 "edition":"java","period":"24h","from":"2026-12-05T09:31:52.374Z","to":"2026-12-06T09:31:52.374Z",
			 "bucket_seconds":3600,
			 "summary":{"samples":10,"online_samples":8,"offline_samples":2,"observed_online_percentage":80,
			  "peak_players":150,"covered_buckets":3,"total_buckets":25,"coverage_percentage":12},
			 "points":[
			  {"timestamp":"2026-12-05T09:00:00.000Z","samples":3,"online_samples":3,"offline_samples":0,
			   "average_players":100.5,"min_players":90,"max_players":110,"average_ping":40.2},
			  {"timestamp":"2026-12-05T11:00:00.000Z","samples":2,"online_samples":0,"offline_samples":2,
			   "average_players":null,"min_players":null,"max_players":null,"average_ping":null},
			  {"timestamp":"not-a-date","samples":1},
			  {"timestamp":"2026-12-06T09:00:00.000Z","samples":5,"online_samples":5,"offline_samples":0,
			   "average_players":140,"min_players":130,"max_players":150,"average_ping":38}
			 ],
			 "transitions":[{"timestamp":"2026-12-05T11:00:00.000Z","online":false}],
			 "measurement":"Snapshots are recorded on meaningful changes or an hourly heartbeat."}}
			""";

	@Test
	void mapsHistoryAndDropsUnparseablePoints() {
		ServerHistory history = DtoMapper.toServerHistory(gson.fromJson(HISTORY_JSON, HistoryResponseDto.class), HistoryPeriod.DAY);
		assertEquals(HistoryPeriod.DAY, history.period());
		assertEquals(3600, history.bucketSeconds());
		assertEquals(3, history.points().size());
		assertEquals(80.0, history.summary().observedOnlinePercentage());
		assertEquals(150.0, history.summary().peakPlayers());
		assertEquals(25, history.summary().totalBuckets());
		assertNull(history.points().get(1).averagePlayers());
		assertEquals("Snapshots are recorded on meaningful changes or an hourly heartbeat.", history.measurementNote());
	}

	@Test
	void historyWithoutTimeRangeIsMalformed() {
		HistoryResponseDto dto = gson.fromJson("{\"success\":true,\"data\":{\"bucket_seconds\":3600}}", HistoryResponseDto.class);
		McapiApiException e = assertThrows(McapiApiException.class, () -> DtoMapper.toServerHistory(dto, HistoryPeriod.DAY));
		assertEquals(McapiApiException.Kind.MALFORMED_RESPONSE, e.kind());
	}

	@Test
	void historyWithInvalidBucketIsMalformed() {
		HistoryResponseDto dto = gson.fromJson("""
				{"data":{"from":"2026-12-05T00:00:00Z","to":"2026-12-06T00:00:00Z","bucket_seconds":0}}
				""", HistoryResponseDto.class);
		McapiApiException e = assertThrows(McapiApiException.class, () -> DtoMapper.toServerHistory(dto, HistoryPeriod.DAY));
		assertEquals(McapiApiException.Kind.MALFORMED_RESPONSE, e.kind());
	}

	@Test
	void cleanTextRemovesFormattingAndControlCharacters() {
		assertEquals("Red Bold", DtoMapper.cleanText("§cRed §lBold\u0000‮"));
		assertNull(DtoMapper.cleanText(" \u0007 "));
		assertEquals(DtoMapper.MAX_TEXT_LENGTH, DtoMapper.cleanText("x".repeat(1000)).length());
		assertEquals("a", DtoMapper.cleanText("a§"));
	}

	@Test
	void cleanTextCollapsesPaddedWhitespace() {
		assertEquals("FREE DONATE /FREE >", DtoMapper.cleanText("  FREE   DONATE      /FREE >   "));
		assertEquals("a b", DtoMapper.cleanText("a		b"));
		assertNull(DtoMapper.cleanText("   "));
	}
}
