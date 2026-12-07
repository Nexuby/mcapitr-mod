package tr.mcapi.mod.infrastructure.http;

import java.io.ByteArrayOutputStream;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;

/**
 * Collects a response body into a byte array and aborts the download as soon as it grows past a fixed limit.
 */
final class LimitedBodySubscriber implements HttpResponse.BodySubscriber<byte[]> {
	private final int maxBytes;
	private final CompletableFuture<byte[]> result = new CompletableFuture<>();
	private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
	private Flow.Subscription subscription;

	LimitedBodySubscriber(int maxBytes, long declaredLength) {
		this.maxBytes = maxBytes;
		if (declaredLength > maxBytes) {
			result.completeExceptionally(new ResponseTooLargeException(maxBytes));
		}
	}

	static HttpResponse.BodyHandler<byte[]> handler(int maxBytes) {
		return info -> new LimitedBodySubscriber(maxBytes, info.headers().firstValueAsLong("content-length").orElse(-1L));
	}

	@Override
	public void onSubscribe(Flow.Subscription subscription) {
		this.subscription = subscription;
		if (result.isDone()) {
			subscription.cancel();
		} else {
			subscription.request(1);
		}
	}

	@Override
	public void onNext(List<ByteBuffer> items) {
		if (result.isDone()) {
			return;
		}
		for (ByteBuffer item : items) {
			int remaining = item.remaining();
			if (buffer.size() + (long) remaining > maxBytes) {
				subscription.cancel();
				result.completeExceptionally(new ResponseTooLargeException(maxBytes));
				return;
			}
			byte[] chunk = new byte[remaining];
			item.get(chunk);
			buffer.write(chunk, 0, chunk.length);
		}
		subscription.request(1);
	}

	@Override
	public void onError(Throwable throwable) {
		result.completeExceptionally(throwable);
	}

	@Override
	public void onComplete() {
		result.complete(buffer.toByteArray());
	}

	@Override
	public CompletionStage<byte[]> getBody() {
		return result;
	}

	/** Not an IOException on purpose: an oversized body is never retried. */
	static final class ResponseTooLargeException extends RuntimeException {
		ResponseTooLargeException(int maxBytes) {
			super("response body exceeds " + maxBytes + " bytes");
		}
	}
}
