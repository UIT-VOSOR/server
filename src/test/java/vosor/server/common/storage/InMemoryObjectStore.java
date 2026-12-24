package vosor.server.common.storage;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import java.util.Map;
import java.util.OptionalLong;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

import vosor.server.common.FileStorage.UploadTicket;

/** Kho file giả trong bộ nhớ cho test; {@link #upload} thay cho request {@code PUT} của client. */
public class InMemoryObjectStore implements ObjectStore {

	private final Map<String, byte[]> objects = new ConcurrentHashMap<>();

	public void upload(UploadTicket ticket, byte[] content) {
		objects.put(ticket.uploadKey(), content);
	}

	public boolean contains(String key) {
		return objects.containsKey(key);
	}

	public boolean isEmpty() {
		return objects.isEmpty();
	}

	@Override
	public URI presignPut(String key, String contentType, long size, Duration timeToLive) {
		return URI.create("https://storage.test/" + key + "?method=PUT&expires=" + timeToLive.toSeconds());
	}

	@Override
	public URI presignGet(String key, @Nullable String downloadName, Duration timeToLive) {
		return URI.create("https://storage.test/" + key + "?method=GET&expires=" + timeToLive.toSeconds());
	}

	@Override
	public OptionalLong size(String key) {
		byte[] content = objects.get(key);
		return content != null ? OptionalLong.of(content.length) : OptionalLong.empty();
	}

	@Override
	public boolean copy(String sourceKey, String targetKey, String contentType) {
		byte[] content = objects.get(sourceKey);
		if (content == null) {
			return false;
		}
		objects.put(targetKey, content);
		return true;
	}

	@Override
	public InputStream open(String key) {
		return new ByteArrayInputStream(objects.get(key));
	}

	@Override
	public void delete(String key) {
		objects.remove(key);
	}

}
