// Class cố ý vi phạm luật phân lớp, chỉ dùng cho LayeredArchitectureTests.rulesDetectViolations.
package vosor.archfixture.sample.domain;

import jakarta.persistence.EntityManager;

import vosor.archfixture.sample.application.SampleService;

public class BadEntity {

	SampleService service;

	EntityManager entityManager;

}
