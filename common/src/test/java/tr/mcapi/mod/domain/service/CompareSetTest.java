package tr.mcapi.mod.domain.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import tr.mcapi.mod.domain.model.Edition;
import tr.mcapi.mod.validation.ServerAddress;

class CompareSetTest {
	@Test
	void keepsOrderRejectsDuplicatesAndStopsAtFive() throws Exception {
		CompareSet set = new CompareSet();
		for (int i = 0; i < CompareSet.MAX_SERVERS; i++) {
			assertEquals(CompareSet.AddResult.ADDED, set.add(ServerAddress.parse("s" + i + ".example.net"), Edition.JAVA, null));
		}
		assertEquals(CompareSet.AddResult.DUPLICATE, set.add(ServerAddress.parse("s0.example.net:25565"), Edition.JAVA, null));
		assertEquals(CompareSet.AddResult.FULL, set.add(ServerAddress.parse("extra.example.net"), Edition.JAVA, null));
		assertTrue(set.remove(ServerAddress.parse("s0.example.net"), Edition.JAVA));
		assertFalse(set.contains(ServerAddress.parse("s0.example.net"), Edition.JAVA));
		assertEquals("s1.example.net", set.list().get(0).address().toDisplayString());
		assertEquals(CompareSet.AddResult.ADDED, set.add(ServerAddress.parse("extra.example.net"), Edition.JAVA, null));
		assertEquals(CompareSet.MAX_SERVERS, set.list().size());
	}
}
