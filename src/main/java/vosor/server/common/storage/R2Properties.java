package vosor.server.common.storage;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * Cấu hình Cloudflare R2 ({@code vosor.storage.r2.*}).
 *
 * @param endpoint {@code https://<account-id>.r2.cloudflarestorage.com}
 */
@ConfigurationProperties("vosor.storage.r2")
record R2Properties(@Nullable String endpoint, @Nullable String bucket, @Nullable String accessKeyId,
		@Nullable String secretAccessKey) {

	boolean isComplete() {
		return StringUtils.hasText(endpoint) && StringUtils.hasText(bucket) && StringUtils.hasText(accessKeyId)
				&& StringUtils.hasText(secretAccessKey);
	}

	/** Không để khóa lọt vào log. */
	@Override
	public String toString() {
		return "R2Properties[endpoint=%s, bucket=%s]".formatted(endpoint, bucket);
	}

}
