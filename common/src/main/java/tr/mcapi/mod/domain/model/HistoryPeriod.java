package tr.mcapi.mod.domain.model;

/** History windows supported by {@code GET /history/{address}?period=}. */
public enum HistoryPeriod {
	DAY("24h"),
	WEEK("7d"),
	MONTH("30d");

	private final String apiValue;

	HistoryPeriod(String apiValue) {
		this.apiValue = apiValue;
	}

	public String apiValue() {
		return apiValue;
	}
}