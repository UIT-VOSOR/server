package vosor.server.common.events;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.modulith.events.ApplicationModuleListener;

/**
 * Listener mẫu: ghi lại sự kiện đã nhận, hoặc ném lỗi khi {@link #failing} bật để publication
 * ở trạng thái chưa hoàn tất. Không phải {@code @Component}: test tự đăng ký bean khi cần.
 *
 * <p>Trạng thái để static vì test khởi động lại ứng dụng dùng hai context khác nhau, mà publication
 * gắn với listener qua định danh phương thức nên phải là cùng một lớp.
 */
class SampleEventListener {

	static final AtomicBoolean failing = new AtomicBoolean();

	static final Set<SampleEvent> received = ConcurrentHashMap.newKeySet();

	@ApplicationModuleListener
	void on(SampleEvent event) {
		if (failing.get()) {
			throw new IllegalStateException("Lỗi giả lập khi xử lý " + event);
		}
		received.add(event);
	}

	static void reset() {
		failing.set(false);
		received.clear();
	}

}
