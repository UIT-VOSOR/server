package vosor.server.common.web;

import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.parameters.Parameter;
import org.junit.jupiter.api.Test;
import org.springframework.web.method.HandlerMethod;

import vosor.server.common.CursorPageRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Endpoint nhận {@link CursorPageRequest} được mô tả hai tham số query {@code cursor}, {@code size} trong OpenAPI.
 */
class CursorPageOpenApiTests {

	final OpenApiConfig config = new OpenApiConfig();

	@Test
	void addsCursorAndSizeParameters() throws NoSuchMethodException {
		Operation operation = customize("paged");

		assertThat(operation.getParameters()).extracting(Parameter::getName, Parameter::getIn)
				.containsExactly(tuple("cursor", "query"),
						tuple("size", "query"));
		assertThat(operation.getParameters().get(1).getSchema().getMaximum()).isEqualByComparingTo("100");
	}

	@Test
	void leavesOtherEndpointsUntouched() throws NoSuchMethodException {
		assertThat(customize("notPaged").getParameters()).isNull();
	}

	private Operation customize(String methodName) throws NoSuchMethodException {
		Sample sample = new Sample();
		HandlerMethod method = methodName.equals("paged")
				? new HandlerMethod(sample, Sample.class.getDeclaredMethod("paged", CursorPageRequest.class))
				: new HandlerMethod(sample, Sample.class.getDeclaredMethod("notPaged"));
		return config.cursorPageParameters().customize(new Operation(), method);
	}

	static class Sample {

		void paged(CursorPageRequest page) {
		}

		void notPaged() {
		}

	}

}
