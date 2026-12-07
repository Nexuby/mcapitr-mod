package tr.mcapi.mod.testsupport;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Local HTTP server for integration tests (JDK built-in, loopback only). Responses are scripted in order;
 * a request without a scripted response gets HTTP 500 and is recorded so tests can detect it.
 */
public final class MockApiServer implements AutoCloseable {
	public record Recorded(String method, String rawPath, String rawQuery, Headers headers) {
	}

	@FunctionalInterface
	public interface Responder {
		void respond(HttpExchange exchange) throws IOException;
	}

	private final HttpServer server;
	private final ExecutorService executor = Executors.newCachedThreadPool();
	private final ConcurrentLinkedDeque<Responder> script = new ConcurrentLinkedDeque<>();
	private final List<Recorded> requests = new CopyOnWriteArrayList<>();

	private MockApiServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		server.setExecutor(executor);
		server.createContext("/", exchange -> {
			requests.add(new Recorded(exchange.getRequestMethod(), exchange.getRequestURI().getRawPath(),
					exchange.getRequestURI().getRawQuery(), exchange.getRequestHeaders()));
			Responder responder = script.pollFirst();
			try {
				if (responder == null) {
					send(exchange, 500, "{\"error\":\"no scripted response\"}");
				} else {
					responder.respond(exchange);
				}
			} catch (IOException e) {
				// client went away (cancellation / timeout tests)
			} finally {
				exchange.close();
			}
		});
		server.start();
	}

	public static MockApiServer start() throws IOException {
		return new MockApiServer();
	}

	public URI baseUri() {
		return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/api/v1");
	}

	public MockApiServer enqueue(Responder responder) {
		script.addLast(responder);
		return this;
	}

	public MockApiServer enqueueJson(int status, String body, String... headerPairs) {
		return enqueue(json(status, body, headerPairs));
	}

	public List<Recorded> requests() {
		return List.copyOf(requests);
	}

	public int requestCount() {
		return requests.size();
	}

	public static Responder json(int status, String body, String... headerPairs) {
		return exchange -> {
			for (int i = 0; i + 1 < headerPairs.length; i += 2) {
				exchange.getResponseHeaders().add(headerPairs[i], headerPairs[i + 1]);
			}
			exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
			send(exchange, status, body);
		};
	}

	public static void send(HttpExchange exchange, int status, String body) throws IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
		if (bytes.length > 0) {
			try (OutputStream out = exchange.getResponseBody()) {
				out.write(bytes);
			}
		}
	}

	@Override
	public void close() {
		server.stop(0);
		executor.shutdownNow();
	}
}
