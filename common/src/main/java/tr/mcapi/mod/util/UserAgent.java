package tr.mcapi.mod.util;

/** Builds the User-Agent required by the specification. Contains no user or account data. */
public final class UserAgent {
	private UserAgent() {
	}

	public static String of(String modVersion, String loader, String minecraftVersion) {
		return "MCAPI.TR-Minecraft-Mod/" + clean(modVersion) + " (" + clean(loader) + "; Minecraft/" + clean(minecraftVersion) + ")";
	}

	private static String clean(String value) {
		if (value == null || value.isBlank()) {
			return "unknown";
		}
		StringBuilder out = new StringBuilder(value.length());
		for (int i = 0; i < value.length() && out.length() < 40; i++) {
			char c = value.charAt(i);
			if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '.' || c == '-' || c == '+' || c == '_') {
				out.append(c);
			}
		}
		return out.isEmpty() ? "unknown" : out.toString();
	}
}
