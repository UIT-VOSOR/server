package vosor.server;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Kiểm thử kiến trúc: ranh giới module Spring Modulith và sinh tài liệu module.
 */
class ModularityTests {

	static final ApplicationModules modules = ApplicationModules.of(ServerApplication.class);

	@Test
	void verifiesModuleStructure() {
		modules.verify();
	}

	@Test
	void detectsAllBusinessModules() {
		assertThat(modules.stream().map(module -> module.getIdentifier().toString()))
				.containsExactlyInAnyOrder("portfolio", "marketplace", "bidding", "deal", "wallet",
						"postreport", "moderation", "notification", "messaging", "common");
	}

	/**
	 * Sinh sơ đồ C4/PlantUML và Module Canvas vào {@code build/spring-modulith-docs}.
	 */
	@Test
	void writesDocumentation() {
		new Documenter(modules)
				.writeDocumentation()
				.writeIndividualModulesAsPlantUml();
	}

}
