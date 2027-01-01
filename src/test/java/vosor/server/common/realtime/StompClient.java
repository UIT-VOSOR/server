package vosor.server.common.realtime;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.jspecify.annotations.Nullable;

import static org.assertj.core.api.Assertions.assertThat;

/** Client STOMP tối giản, thấy được nguyên văn frame và mã đóng WebSocket. */
class StompClient implements WebSocket.Listener, AutoCloseable {

	static final String CLOUDFLARE_SECRET = "khoa-cloudflare";

	private static final HttpClient HTTP = HttpClient.newHttpClient();

	private final BlockingQueue<String> frames = new LinkedBlockingQueue<>();

	private final CompletableFuture<Integer> closeCode = new CompletableFuture<>();

	private final StringBuilder partial = new StringBuilder();

	private final WebSocket socket;

	StompClient(int port, String ip, @Nullable String origin) {
		WebSocket.Builder builder = HTTP.newWebSocketBuilder().subprotocols("v12.stomp")
				.connectTimeout(Duration.ofSeconds(10)).header("CF-Connecting-IP", ip)
				.header("X-Vosor-Edge-Secret", CLOUDFLARE_SECRET);
		if (origin != null) {
			builder.header("Origin", origin);
		}
		this.socket = builder.buildAsync(URI.create("ws://localhost:" + port + "/ws"), this).join();
	}

	/**
	 * Chờ một chút sau CONNECTED: nếu frame kế tiếp bị từ chối khi luồng gửi CONNECTED chưa nhả khóa, Spring đóng kết nối
	 * mà bỏ mất frame ERROR (xem {@code ConcurrentWebSocketSessionDecorator#close}).
	 *
	 * @param header dòng header xác thực; rỗng là Khách
	 */
	String connect(String header) {
		String frame = exchange(
				"CONNECT\naccept-version:1.2\nhost:vosor\n" + (header.isEmpty() ? "" : header + "\n") + "\n");
		try {
			Thread.sleep(50);
		}
		catch (InterruptedException ex) {
			throw new IllegalStateException(ex);
		}
		return frame;
	}

	/** Chờ RECEIPT không dùng được vì simple broker không gửi; kiểm tra bằng tin nhắn nhận được. */
	void subscribe(String destination) {
		send("SUBSCRIBE\nid:" + destination.hashCode() + "\ndestination:" + destination + "\n\n");
	}

	String exchange(String frame) {
		send(frame);
		return next();
	}

	void send(String frame) {
		socket.sendText(frame + "\0", true).join();
	}

	String next() {
		String frame = poll(Duration.ofSeconds(10));
		assertThat(frame).as("frame từ server").isNotNull();
		return frame;
	}

	@Nullable String poll(Duration timeout) {
		try {
			return frames.poll(timeout.toMillis(), TimeUnit.MILLISECONDS);
		}
		catch (InterruptedException ex) {
			throw new IllegalStateException(ex);
		}
	}

	int closeCode() {
		return closeCode.orTimeout(10, TimeUnit.SECONDS).join();
	}

	boolean isOpen() {
		return !closeCode.isDone();
	}

	@Override
	public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
		partial.append(data);
		if (last) {
			// Bỏ qua heartbeat (chỉ có ký tự xuống dòng)
			if (!partial.toString().isBlank()) {
				frames.add(partial.toString());
			}
			partial.setLength(0);
		}
		webSocket.request(1);
		return null;
	}

	@Override
	public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
		closeCode.complete(statusCode);
		return null;
	}

	@Override
	public void onError(WebSocket webSocket, Throwable error) {
		closeCode.complete(-1);
	}

	@Override
	public void close() {
		socket.abort();
		closeCode.complete(-1);
	}

}
