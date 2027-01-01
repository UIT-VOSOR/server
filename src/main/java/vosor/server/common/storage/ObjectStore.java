package vosor.server.common.storage;

import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import java.util.OptionalLong;

import org.jspecify.annotations.Nullable;

/** Thao tác cơ bản của nhà cung cấp kho file; quy tắc nghiệp vụ nằm ở {@link DefaultFileStorage}. */
interface ObjectStore {

	/** URL {@code PUT} ký kèm {@code Content-Type} và {@code Content-Length}. */
	URI presignPut(String key, String contentType, long size, Duration timeToLive);

	URI presignGet(String key, @Nullable String downloadName, Duration timeToLive);

	/** Kích thước file, hoặc rỗng nếu không tồn tại. */
	OptionalLong size(String key);

	/** Sao chép trong kho và đặt lại {@code Content-Type}; trả về {@code false} nếu file nguồn không tồn tại. */
	boolean copy(String sourceKey, String targetKey, String contentType);

	InputStream open(String key);

	void delete(String key);

}
