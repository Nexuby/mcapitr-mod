package tr.mcapi.mod.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.util.Base64;

import org.junit.jupiter.api.Test;

class ServerIconTest {
	/** Signature plus an IHDR chunk header; enough for the checks done here (Minecraft decodes the rest). */
	static String dataUrl(int width, int height) {
		ByteBuffer buffer = ByteBuffer.allocate(33);
		buffer.put(new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'});
		buffer.putInt(13).put(new byte[] {'I', 'H', 'D', 'R'}).putInt(width).putInt(height);
		buffer.put(new byte[] {8, 6, 0, 0, 0}).putInt(0);
		return "data:image/png;base64," + Base64.getEncoder().encodeToString(buffer.array());
	}

	@Test
	void acceptsVanillaSizedPng() {
		ServerIcon icon = ServerIcon.fromDataUrl(dataUrl(64, 64)).orElseThrow();
		assertEquals(64, icon.width());
		assertEquals(64, icon.height());
		assertTrue(icon.hash().matches("[0-9a-f]{16}"));
		assertEquals(33, icon.png().length);
	}

	@Test
	void rejectsMissingWrongTypeOversizedAndMalformed() {
		assertTrue(ServerIcon.fromDataUrl(null).isEmpty());
		assertTrue(ServerIcon.fromDataUrl("data:image/jpeg;base64,AAAA").isEmpty());
		assertTrue(ServerIcon.fromDataUrl("data:image/png;base64,not base64!").isEmpty());
		assertTrue(ServerIcon.fromDataUrl("data:image/png;base64,AAAAAAAA").isEmpty());
		assertTrue(ServerIcon.fromDataUrl(dataUrl(4096, 4096)).isEmpty());
		assertTrue(ServerIcon.fromDataUrl(dataUrl(0, 64)).isEmpty());
		assertTrue(ServerIcon.fromDataUrl("data:image/png;base64," + "A".repeat(ServerIcon.MAX_DATA_URL_LENGTH)).isEmpty());
	}
}
