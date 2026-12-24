package vosor.server.common.storage;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import vosor.server.common.FileCategory;
import vosor.server.common.FileStorage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

class StorageConfigTests {

	final ApplicationContextRunner context = new ApplicationContextRunner().withUserConfiguration(StorageConfig.class);

	@Test
	void startsWithoutR2SettingsButFailsOnUse() {
		context.withPropertyValues("vosor.storage.r2.endpoint=").run(ctx -> {
			FileStorage storage = ctx.getBean(FileStorage.class);
			assertThatIllegalStateException()
					.isThrownBy(() -> storage.createUpload(FileCategory.LOGO, 1, "image/png", 10))
					.withMessageContaining("R2_ENDPOINT");
		});
	}

	@Test
	void fakeReplacesR2InTests() {
		context.withUserConfiguration(FakeStorageConfiguration.class).run(ctx -> assertThat(
				ctx.getBean(FileStorage.class).createUpload(FileCategory.LOGO, 1, "image/png", 10).url())
				.hasHost("storage.test"));
	}

}
