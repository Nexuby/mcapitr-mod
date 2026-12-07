package tr.mcapi.mod.api.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;

import tr.mcapi.mod.api.dto.DiagnosticsResponseDto;
import tr.mcapi.mod.api.dto.StatsDto;
import tr.mcapi.mod.api.dto.TrendResponseDto;
import tr.mcapi.mod.api.exception.McapiApiException;
import tr.mcapi.mod.domain.model.Availability;
import tr.mcapi.mod.domain.model.Diagnosis;
import tr.mcapi.mod.domain.model.Edition;
import tr.mcapi.mod.domain.model.GlobalStats;
import tr.mcapi.mod.domain.model.TrendPage;
import tr.mcapi.mod.domain.model.TrendServer;

/** Hand-written fixtures shaped like the OpenAPI TrendResponse, stats and diagnostics bodies. */
class InsightsMappingTest {
	private final Gson gson = new Gson();

	@Test
	void mapsTrendPageWithRanksAndSkipsPrivateAddresses() {
		String json = """
				{"success":true,"data":[
				 {"server_id":"a","hostname":"play.example.net","port":25565,"edition":"java","trend_score":812.5,
				  "daily_growth":-12.5,"is_online":true,"stale":false,"checked_at":"2026-12-06T09:00:00Z",
				  "players_online":120,"players_max":500,"version":"Paper 26.3","record_players":900,"uptime_percentage":98.2},
				 {"server_id":"b","hostname":"192.168.1.5","port":25565,"edition":"java","trend_score":700},
				 {"server_id":"c","address":"pe.example.net:19132","edition":"bedrock","trend_score":"NaN",
				  "is_online":true,"stale":true,"players_online":-3,"uptime_percentage":140}
				],"meta":{"page":2,"nextPage":3,"hasNext":true}}
				""";
		TrendPage page = DtoMapper.toTrendPage(gson.fromJson(json, TrendResponseDto.class), 2, 25);

		assertEquals(2, page.page());
		assertEquals(3, page.nextPage());
		assertTrue(page.hasNext());
		assertEquals(1, page.skippedEntries());
		assertEquals(2, page.servers().size());

		TrendServer first = page.servers().get(0);
		assertEquals(26, first.rank(), "rank continues from the previous pages");
		assertEquals(812.5, first.trendScore());
		assertEquals(-12.5, first.dailyGrowth());
		assertEquals(900, first.recordPlayers());
		assertEquals(98.2, first.observedOnlinePercentage());
		assertEquals(Availability.ONLINE, first.server().availability());
		assertEquals(120, first.server().playersOnline());

		TrendServer bedrock = page.servers().get(1);
		assertEquals(28, bedrock.rank(), "position in the API order is kept even when an entry is skipped");
		assertEquals(Edition.BEDROCK, bedrock.server().edition());
		assertEquals(Availability.STALE, bedrock.server().availability());
		assertNull(bedrock.trendScore());
		assertNull(bedrock.server().playersOnline());
	}

	@Test
	void trendPageWithoutDataIsMalformed() {
		assertThrows(McapiApiException.class,
				() -> DtoMapper.toTrendPage(gson.fromJson("{\"success\":true}", TrendResponseDto.class), 1, 25));
	}

	@Test
	void lastTrendPageHasNoNext() {
		TrendPage page = DtoMapper.toTrendPage(
				gson.fromJson("{\"data\":[],\"meta\":{\"page\":4,\"nextPage\":null,\"hasNext\":false}}", TrendResponseDto.class), 4, 25);
		assertFalse(page.hasNext());
		assertNull(page.nextPage());
	}

	@Test
	void mapsStatsAndDropsNegativeValues() {
		GlobalStats stats = DtoMapper.toGlobalStats(gson.fromJson(
				"{\"onlineServers\":3200,\"offlineServers\":-1,\"activePlayers\":150000,\"serverQueries\":9876543210,\"extra\":true}",
				StatsDto.class));
		assertEquals(3200, stats.onlineServers());
		assertNull(stats.offlineServers());
		assertEquals(150000L, stats.activePlayers());
		assertEquals(9876543210L, stats.serverQueries());
	}

	@Test
	void mapsDiagnosis() {
		String json = """
				{"success":true,"data":{"address":"play.example.net","edition":"java","state":"reachable",
				 "checked_at":"2026-12-06T09:00:00Z","duration_ms":412,"target":{"host":"mc.example.net","port":25577},
				 "steps":[
				  {"id":"dns","state":"ok","code":"DNS_RESOLVED","details":{"addresses":["203.0.113.10","203.0.113.11"]}},
				  {"id":"srv","state":"warning","code":"SRV_NOT_FOUND"},
				  {"id":"transport","state":"ok","code":"TCP_CONNECTED","details":{"ip":"203.0.113.10","port":25577}},
				  {"id":"protocol","state":"weird","code":"<script>"},
				  null
				 ],
				 "server":{"connected":true,"valid":true,"code":"STATUS_OK","latency_ms":38.5,"version":"Paper 26.3",
				  "players_online":12,"players_max":100}}}
				""";
		Diagnosis d = DtoMapper.toDiagnosis(gson.fromJson(json, DiagnosticsResponseDto.class));

		assertEquals("reachable", d.state());
		assertEquals("mc.example.net", d.targetHost());
		assertEquals(25577, d.targetPort());
		assertEquals(4, d.steps().size());
		assertEquals(Diagnosis.StepResult.PASSED, d.steps().get(0).result());
		assertEquals("203.0.113.10 +1", d.steps().get(0).detail());
		assertEquals(Diagnosis.StepResult.WARNING, d.steps().get(1).result());
		assertNull(d.steps().get(1).detail());
		assertEquals("203.0.113.10:25577", d.steps().get(2).detail());
		assertEquals(Diagnosis.StepResult.UNKNOWN, d.steps().get(3).result());
		assertNull(d.steps().get(3).code(), "codes that are not plain identifiers are dropped");
		assertTrue(d.serverValid());
		assertEquals("STATUS_OK", d.serverCode());
		assertEquals(38.5, d.latencyMs());
		assertEquals(12, d.playersOnline());
	}

	@Test
	void diagnosisWithoutStateIsMalformed() {
		assertThrows(McapiApiException.class,
				() -> DtoMapper.toDiagnosis(gson.fromJson("{\"success\":true,\"data\":{}}", DiagnosticsResponseDto.class)));
		assertThrows(McapiApiException.class,
				() -> DtoMapper.toDiagnosis(gson.fromJson("{\"success\":true}", DiagnosticsResponseDto.class)));
	}
}
