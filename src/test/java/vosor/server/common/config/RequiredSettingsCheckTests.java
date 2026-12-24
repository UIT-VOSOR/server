package vosor.server.common.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class RequiredSettingsCheckTests {

	final ApplicationContextRunner context = new ApplicationContextRunner()
			.withUserConfiguration(RequiredSettingsCheck.class);

	@Test
	void failsWhenVariableIsMissing() {
		context.withPropertyValues("vosor.sample.secret=${BIEN_KHONG_CO}").run(ctx -> assertThat(ctx).getFailure()
				.hasMessageContaining("BIEN_KHONG_CO"));
	}

	@Test
	void acceptsDefaultEmptyAndResolvedValues() {
		context.withPropertyValues("vosor.a=${BIEN_KHONG_CO:mac-dinh}", "vosor.b=${BIEN_KHONG_CO:}",
				"vosor.c=${vosor.a}", "vosor.d=10").run(ctx -> assertThat(ctx).hasNotFailed());
	}

}
