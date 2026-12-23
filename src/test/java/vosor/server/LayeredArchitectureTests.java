package vosor.server;

import java.util.List;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Kiểm thử kiến trúc bên trong mỗi module (Clean Architecture, C-ARC-05): phụ thuộc chỉ hướng vào trong.
 *
 * <pre>
 * adapter.in  ──►  application  ──►  domain
 * adapter.out ──►  application, domain
 * </pre>
 *
 * <p>Luật áp cho mọi module {@code vosor.server.<module>}; ranh giới giữa các module do {@link ModularityTests} kiểm
 * tra. Module còn trống nên các luật cho phép không có class nào khớp.
 */
class LayeredArchitectureTests {

	static final String BASE_PACKAGE = "vosor.server";

	static List<ArchRule> rules(String basePackage) {
		String domain = basePackage + ".*.domain..";
		String application = basePackage + ".*.application..";
		String adapter = basePackage + ".*.adapter..";
		String adapterIn = basePackage + ".*.adapter.in..";
		String adapterOut = basePackage + ".*.adapter.out..";

		return List.of(
				noClasses().that().resideInAPackage(domain)
						.should().dependOnClassesThat().resideInAnyPackage(application, adapter)
						.as("domain không phụ thuộc application, adapter")
						.allowEmptyShould(true),
				noClasses().that().resideInAPackage(domain)
						.should().dependOnClassesThat().resideInAnyPackage("org.springframework..",
								"jakarta.persistence..", "org.hibernate..")
						.as("domain không phụ thuộc Spring, JPA")
						.allowEmptyShould(true),
				noClasses().that().resideInAPackage(application)
						.should().dependOnClassesThat().resideInAPackage(adapter)
						.as("application không phụ thuộc adapter")
						.allowEmptyShould(true),
				noClasses().that().resideInAPackage(adapterIn)
						.should().dependOnClassesThat().resideInAnyPackage(adapterOut, domain)
						.as("adapter.in chỉ gọi application, không dùng adapter.out hay domain")
						.allowEmptyShould(true),
				noClasses().that().resideInAPackage(adapterOut)
						.should().dependOnClassesThat().resideInAPackage(adapterIn)
						.as("adapter.out không phụ thuộc adapter.in")
						.allowEmptyShould(true));
	}

	@Test
	void layersDependInward() {
		JavaClasses mainClasses = new ClassFileImporter()
				.withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
				.importPackages(BASE_PACKAGE);

		rules(BASE_PACKAGE).forEach(rule -> rule.check(mainClasses));
	}

	/**
	 * Luật thật sự bắt được vi phạm: chạy trên các class cố ý sai ở {@code vosor.archfixture} (chỉ có trong test,
	 * nằm ngoài {@code vosor.server} nên không bị coi là module).
	 */
	@Test
	void rulesDetectViolations() {
		JavaClasses fixtures = new ClassFileImporter().importPackages("vosor.archfixture");

		List<Boolean> violated = rules("vosor.archfixture").stream()
				.map(rule -> rule.evaluate(fixtures).hasViolation())
				.toList();

		assertThat(violated).containsOnly(true);
	}

}
