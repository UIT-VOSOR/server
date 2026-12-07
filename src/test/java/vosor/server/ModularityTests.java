package vosor.server;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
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
	 * Quy ước sự kiện giữa module (xem CLAUDE.md): lớp tên {@code *Event} hoặc {@code *EventV<n>} là record
	 * nằm ở package gốc của module, tức là API công khai mà module khác được phép nghe.
	 */
	@Test
	void eventsAreRecordsInModuleRootPackage() {
		JavaClasses mainClasses = new ClassFileImporter()
				.withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
				.importPackages("vosor.server");

		classes().that().haveSimpleNameEndingWith("Event")
				.or().haveSimpleNameContaining("EventV")
				.should().beRecords()
				.andShould(resideInModuleRootPackage())
				.allowEmptyShould(true)
				.check(mainClasses);
	}

	private static ArchCondition<JavaClass> resideInModuleRootPackage() {
		return new ArchCondition<>("reside in the root package of an application module") {
			@Override
			public void check(JavaClass type, ConditionEvents events) {
				boolean inRoot = modules.getModuleByType(type.getName())
						.map(module -> module.getBasePackage().getName().equals(type.getPackageName()))
						.orElse(false);
				events.add(new SimpleConditionEvent(type, inRoot,
						type.getName() + " không nằm ở package gốc của module"));
			}
		};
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
