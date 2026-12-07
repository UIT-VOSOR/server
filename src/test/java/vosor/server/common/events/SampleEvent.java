package vosor.server.common.events;

import java.util.UUID;

/**
 * Sự kiện mẫu chỉ dùng trong test của event publication registry.
 */
record SampleEvent(UUID id) {

	static SampleEvent random() {
		return new SampleEvent(UUID.randomUUID());
	}

}
