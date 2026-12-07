package tr.mcapi.mod.fabric.screen;

import java.time.Instant;
import java.util.Locale;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import tr.mcapi.mod.domain.model.Diagnosis;
import tr.mcapi.mod.domain.model.ServerSummary;
import tr.mcapi.mod.fabric.rendering.UiText;
import tr.mcapi.mod.ui.DisplayFormat;
import tr.mcapi.mod.ui.LoadState;
import tr.mcapi.mod.ui.RequestTracker;

/**
 * Connection check from MCAPI.TR's probe location ({@code GET /diagnostics/{address}}). It runs only when the
 * player presses the button, and the screen states that it does not test the player's own connection.
 */
public final class DiagnosticsScreen extends BrandedScreen {
	private static final int LINE = 11;
	private static final int MAX_WIDTH = 440;
	/** Codes that have a translated explanation; others are shown as the raw code. */
	private static final Set<String> KNOWN_CODES = Set.of("DNS_RESOLVED", "DNS_NO_RECORD", "DNS_ERROR", "PRIVATE_TARGET",
			"SRV_RESOLVED", "SRV_NOT_PRESENT", "SRV_UNAVAILABLE", "SRV_LOOKUP_ERROR", "BEDROCK_EXPLICIT_PORT",
			"SRV_EXPLICIT_PORT", "NO_RESOLVED_ADDRESS", "TCP_CONNECTED", "UDP_RESPONSE", "HTTPS_RESPONSE",
			"CONNECTION_REFUSED", "TIMEOUT", "NETWORK_ERROR", "CONNECTION_CLOSED", "UDP_NO_RESPONSE", "JAVA_RESPONSE",
			"BEDROCK_RESPONSE", "LEGACY_RESPONSE", "PROTOCOL_UNCONFIRMED", "NO_PROTOCOL_RESPONSE");
	private static final Set<String> KNOWN_STEPS = Set.of("dns", "srv", "transport", "protocol");
	private static final Set<String> KNOWN_STATES = Set.of("reachable", "unreachable", "inconclusive", "blocked");

	private final ServerSummary server;
	private final RequestTracker<Diagnosis> tracker = new RequestTracker<>(Minecraft.getInstance()::execute);
	private LoadState<Diagnosis> state;
	private Button runButton;

	public DiagnosticsScreen(BrowserContext context, Screen parent, ServerSummary server) {
		super(Component.translatable("liveserverbrowser.diagnostics.title"), context, parent);
		this.server = server;
	}

	@Override
	protected void init() {
		int centerX = width / 2;
		int y = buttonRowY();
		runButton = addRenderableWidget(Button.builder(Component.translatable("liveserverbrowser.diagnostics.run"),
				b -> run()).bounds(centerX - 104, y, 100, BUTTON_HEIGHT).build());
		addRenderableWidget(Button.builder(Component.translatable("liveserverbrowser.button.back"),
				b -> onClose()).bounds(centerX + 4, y, 100, BUTTON_HEIGHT).build());
		updateButtons();
	}

	private void run() {
		tracker.start(() -> context.services().serverData().diagnose(server.address(), server.edition()), newState -> {
			state = newState;
			updateButtons();
		});
	}

	private void updateButtons() {
		if (runButton != null) {
			runButton.active = !(state instanceof LoadState.Loading<Diagnosis>);
			runButton.setMessage(Component.translatable(state == null ? "liveserverbrowser.diagnostics.run" : "liveserverbrowser.diagnostics.run_again"));
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		Locale locale = UiText.locale(minecraft);
		int left = Math.max(10, width / 2 - MAX_WIDTH / 2);
		int right = Math.min(width - 10, width / 2 + MAX_WIDTH / 2);
		int textWidth = right - left;
		extractBrandHeader(graphics);
		int y = 22;
		y = drawLine(graphics, Component.translatable("liveserverbrowser.diagnostics.target", server.address().toDisplayString(),
				UiText.edition(server.edition())), left, y, textWidth, UiText.WHITE);
		y = drawWrapped(graphics, Component.translatable("liveserverbrowser.diagnostics.scope"), left, y + 2, textWidth, UiText.DARK_GRAY);
		y += 4;
		switch (state) {
			case null -> drawWrapped(graphics, Component.translatable("liveserverbrowser.diagnostics.prompt"), left, y, textWidth, UiText.GRAY);
			case LoadState.Loading<Diagnosis> _ -> drawLine(graphics, Component.translatable("liveserverbrowser.diagnostics.running"), left, y, textWidth, UiText.GRAY);
			case LoadState.Failed<Diagnosis> failed -> {
				int next = drawWrapped(graphics, UiText.error(failed.error()), left, y, textWidth, UiText.RED);
				if (UiText.isApiSideProblem(failed.error())) {
					drawWrapped(graphics, Component.translatable("liveserverbrowser.error.hint"), left, next, textWidth, UiText.GRAY);
				}
			}
			case LoadState.Loaded<Diagnosis> loaded -> drawResult(graphics, loaded.value(), locale, left, textWidth, y);
		}
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		extractPromoFooter(graphics, mouseX, mouseY);
	}

	private void drawResult(GuiGraphicsExtractor graphics, Diagnosis diagnosis, Locale locale, int left, int textWidth, int startY) {
		int y = startY;
		String stateKey = diagnosis.state() != null && KNOWN_STATES.contains(diagnosis.state())
				? "liveserverbrowser.diagnostics.state." + diagnosis.state() : "liveserverbrowser.diagnostics.state.unknown";
		int stateColor = "reachable".equals(diagnosis.state()) ? UiText.GREEN
				: "unreachable".equals(diagnosis.state()) ? UiText.RED : UiText.YELLOW;
		y = drawLine(graphics, Component.translatable(stateKey), left, y, textWidth, stateColor);
		if (diagnosis.targetHost() != null) {
			String target = diagnosis.targetHost() + (diagnosis.targetPort() == null ? "" : ":" + diagnosis.targetPort());
			y = drawLine(graphics, Component.translatable("liveserverbrowser.diagnostics.resolved_target", target), left, y, textWidth, UiText.GRAY);
		}
		y += 3;
		int bottom = contentBottom();
		for (Diagnosis.Step step : diagnosis.steps()) {
			if (y + LINE * 2 > bottom) {
				break;
			}
			Component stepName = KNOWN_STEPS.contains(step.id())
					? Component.translatable("liveserverbrowser.diagnostics.step." + step.id()) : Component.literal(step.id());
			Component result = Component.translatable("liveserverbrowser.diagnostics.result." + step.result().name().toLowerCase(Locale.ROOT));
			String detail = step.detail() == null ? "" : "  (" + step.detail() + ")";
			int color = switch (step.result()) {
				case PASSED -> UiText.GREEN;
				case WARNING -> UiText.YELLOW;
				case FAILED -> UiText.RED;
				case SKIPPED, UNKNOWN -> UiText.GRAY;
			};
			graphics.text(font, Component.literal("[").append(result).append("] "), left, y, color, false);
			int indent = font.width(Component.literal("[").append(result).append("] "));
			graphics.text(font, font.plainSubstrByWidth(stepName.getString() + detail, textWidth - indent), left + indent, y, UiText.WHITE, false);
			y += LINE;
			if (step.code() != null) {
				Component explanation = KNOWN_CODES.contains(step.code())
						? Component.translatable("liveserverbrowser.diagnostics.code." + step.code())
						: Component.literal(step.code());
				y = drawLine(graphics, explanation, left + 10, y, textWidth - 10, UiText.GRAY);
			}
		}
		if (diagnosis.serverValid() && y + LINE <= bottom) {
			y += 3;
			StringBuilder line = new StringBuilder();
			if (diagnosis.latencyMs() != null) {
				line.append(Component.translatable("liveserverbrowser.detail.api_latency", DisplayFormat.rounded(diagnosis.latencyMs(), locale)).getString());
			}
			if (diagnosis.playersOnline() != null) {
				if (!line.isEmpty()) {
					line.append("  |  ");
				}
				line.append(Component.translatable("liveserverbrowser.discover.row.players", DisplayFormat.integer(diagnosis.playersOnline(), locale),
						diagnosis.playersMax() == null ? UiText.unknown().getString() : DisplayFormat.integer(diagnosis.playersMax(), locale)).getString());
			}
			if (diagnosis.version() != null) {
				if (!line.isEmpty()) {
					line.append("  |  ");
				}
				line.append(diagnosis.version());
			}
			y = drawLine(graphics, Component.literal(line.toString()), left, y, textWidth, UiText.WHITE);
		}
		if (diagnosis.checkedAt() != null && y + LINE <= bottom) {
			drawLine(graphics, Component.translatable("liveserverbrowser.diagnostics.checked", UiText.relativeTime(diagnosis.checkedAt(), Instant.now())),
					left, y, textWidth, UiText.DARK_GRAY);
		}
	}

	private int drawLine(GuiGraphicsExtractor graphics, Component text, int x, int y, int maxWidth, int color) {
		graphics.text(font, font.plainSubstrByWidth(text.getString(), maxWidth), x, y, color, false);
		return y + LINE;
	}

	private int drawWrapped(GuiGraphicsExtractor graphics, Component text, int x, int y, int maxWidth, int color) {
		int lineY = y;
		for (FormattedCharSequence line : font.split(text, Math.max(40, maxWidth))) {
			graphics.text(font, line, x, lineY, color, false);
			lineY += font.lineHeight + 1;
		}
		return lineY;
	}

	@Override
	public void removed() {
		tracker.cancel();
		if (state instanceof LoadState.Loading<Diagnosis>) {
			state = null;
		}
		super.removed();
	}
}
