package vosor.server.common.storage;

import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.OptionalLong;

import org.jspecify.annotations.Nullable;
import org.springframework.http.ContentDisposition;
import org.springframework.util.function.SingletonSupplier;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.awscore.presigner.PresignedRequest;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.MetadataDirective;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * Kho file trên Cloudflare R2, qua API tương thích S3.
 *
 * <p>Client chỉ được tạo ở lần dùng đầu tiên, nên dev và test chạy được khi chưa có khóa R2 (gọi tới kho file thì báo
 * lỗi). Profile prod bắt buộc có đủ biến môi trường ngay lúc khởi động.
 */
class R2ObjectStore implements ObjectStore {

	/** R2 không chia vùng; "auto" là giá trị R2 yêu cầu khi ký. */
	private static final Region REGION = Region.of("auto");

	private final R2Properties properties;

	private final SingletonSupplier<S3Client> client;

	private final SingletonSupplier<S3Presigner> presigner;

	R2ObjectStore(R2Properties properties) {
		this.properties = properties;
		this.client = SingletonSupplier.of(this::createClient);
		this.presigner = SingletonSupplier.of(this::createPresigner);
	}

	@Override
	public URI presignPut(String key, String contentType, long size, Duration timeToLive) {
		PutObjectRequest put = PutObjectRequest.builder().bucket(properties.bucket()).key(key)
				.contentType(contentType).contentLength(size).build();
		return uri(presigner.obtain()
				.presignPutObject(request -> request.signatureDuration(timeToLive).putObjectRequest(put)));
	}

	@Override
	public URI presignGet(String key, @Nullable String downloadName, Duration timeToLive) {
		GetObjectRequest.Builder get = GetObjectRequest.builder().bucket(properties.bucket()).key(key);
		if (downloadName != null) {
			get.responseContentDisposition(ContentDisposition.attachment()
					.filename(downloadName, StandardCharsets.UTF_8).build().toString());
		}
		return uri(presigner.obtain()
				.presignGetObject(request -> request.signatureDuration(timeToLive).getObjectRequest(get.build())));
	}

	@Override
	public OptionalLong size(String key) {
		try {
			return OptionalLong.of(client.obtain()
					.headObject(request -> request.bucket(properties.bucket()).key(key)).contentLength());
		}
		catch (S3Exception ex) {
			if (isNotFound(ex)) {
				return OptionalLong.empty();
			}
			throw ex;
		}
	}

	@Override
	public boolean copy(String sourceKey, String targetKey, String contentType) {
		try {
			client.obtain().copyObject(request -> request
					.sourceBucket(properties.bucket()).sourceKey(sourceKey)
					.destinationBucket(properties.bucket()).destinationKey(targetKey)
					.metadataDirective(MetadataDirective.REPLACE).contentType(contentType));
			return true;
		}
		catch (S3Exception ex) {
			if (isNotFound(ex)) {
				return false;
			}
			throw ex;
		}
	}

	@Override
	public InputStream open(String key) {
		return client.obtain().getObject(request -> request.bucket(properties.bucket()).key(key));
	}

	@Override
	public void delete(String key) {
		client.obtain().deleteObject(request -> request.bucket(properties.bucket()).key(key));
	}

	private S3Client createClient() {
		return S3Client.builder()
				.endpointOverride(endpoint())
				.region(REGION)
				.credentialsProvider(credentials())
				.forcePathStyle(true)
				// Mặc định SDK gắn thêm checksum mà kho tương thích S3 có thể không hỗ trợ
				.requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
				.responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
				.httpClient(UrlConnectionHttpClient.create())
				.overrideConfiguration(config -> config.apiCallAttemptTimeout(Duration.ofSeconds(10))
						.apiCallTimeout(Duration.ofSeconds(30)))
				.build();
	}

	private S3Presigner createPresigner() {
		return S3Presigner.builder()
				.endpointOverride(endpoint())
				.region(REGION)
				.credentialsProvider(credentials())
				.serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
				.build();
	}

	private URI endpoint() {
		if (!properties.isComplete()) {
			throw new IllegalStateException(
					"Chưa cấu hình kho file: cần R2_ENDPOINT, R2_BUCKET, R2_ACCESS_KEY_ID, R2_SECRET_ACCESS_KEY");
		}
		return URI.create(properties.endpoint());
	}

	private StaticCredentialsProvider credentials() {
		return StaticCredentialsProvider
				.create(AwsBasicCredentials.create(properties.accessKeyId(), properties.secretAccessKey()));
	}

	private static boolean isNotFound(S3Exception ex) {
		return ex.statusCode() == 404;
	}

	private static URI uri(PresignedRequest request) {
		try {
			return request.url().toURI();
		}
		catch (URISyntaxException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
