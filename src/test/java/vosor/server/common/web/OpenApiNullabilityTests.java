package vosor.server.common.web;

import java.io.UnsupportedEncodingException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import vosor.server.TestcontainersConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

/** Schema của response khai báo {@code required} và null đúng với JSON thật (xem {@link ResponseSchemaNullability}). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class OpenApiNullabilityTests {

	private static final String REF_PREFIX = "#/components/schemas/";

	@Autowired
	MockMvcTester mvc;

	@ParameterizedTest
	@ValueSource(strings = { OpenApiConfig.PUBLIC_GROUP, OpenApiConfig.ADMIN_GROUP })
	void everyResponsePropertyIsRequired(String group) throws UnsupportedEncodingException {
		JsonNode spec = spec(group);
		Set<String> names = reachable(spec, "responses");
		assertThat(names).isNotEmpty();

		List<String> missing = new ArrayList<>();
		for (String name : names) {
			JsonNode schema = schema(spec, name);
			Set<String> required = strings(schema.path("required"));
			schema.path("properties").propertyNames().stream()
					.filter(property -> !required.contains(property))
					.forEach(property -> missing.add(name + "." + property));
		}
		assertThat(missing).isEmpty();
	}

	/** Dùng chung thì request cũng bị bắt buộc gửi mọi trường: phải tách thành hai record. */
	@ParameterizedTest
	@ValueSource(strings = { OpenApiConfig.PUBLIC_GROUP, OpenApiConfig.ADMIN_GROUP })
	void requestsAndResponsesDoNotShareSchemas(String group) throws UnsupportedEncodingException {
		JsonNode spec = spec(group);

		assertThat(reachable(spec, "requestBody")).isNotEmpty().doesNotContainAnyElementsOf(reachable(spec, "responses"));
	}

	@Test
	void nullableFieldsAllowNull() throws UnsupportedEncodingException {
		JsonNode spec = spec(OpenApiConfig.PUBLIC_GROUP);

		JsonNode user = schema(spec, "CurrentUserResponse").path("properties");
		assertThat(user.at("/id/type").asString()).isEqualTo("integer");
		assertThat(strings(user.at("/role/type"))).doesNotContain("null");
		assertThat(strings(user.at("/status/type"))).containsExactlyInAnyOrder("string", "null");
		assertThat(user.at("/status/enum").valueStream().anyMatch(JsonNode::isNull)).isTrue();

		assertThat(strings(schema(spec, "CursorPagePostResponse").at("/properties/nextCursor/type")))
				.containsExactlyInAnyOrder("string", "null");
	}

	@Test
	void nullableReferencesKeepDescription() throws UnsupportedEncodingException {
		JsonNode form = schema(spec(OpenApiConfig.PUBLIC_GROUP), "PostReportResponse").at("/properties/myForm");

		assertThat(form.at("/anyOf/0/$ref").asString()).isEqualTo(REF_PREFIX + "FormInfo");
		assertThat(form.at("/anyOf/1/type").asString()).isEqualTo("null");
		assertThat(form.path("description").asString()).isNotBlank();
	}

	@Test
	void requestsStillFollowBeanValidation() throws UnsupportedEncodingException {
		JsonNode request = schema(spec(OpenApiConfig.PUBLIC_GROUP), "ProposalRequest");

		assertThat(strings(request.path("required"))).containsExactlyInAnyOrder("fieldIds", "name", "startDate");
		assertThat(strings(request.at("/properties/description/type"))).doesNotContain("null");
	}

	private JsonNode spec(String group) throws UnsupportedEncodingException {
		return JsonMapper.shared().readTree(
				mvc.get().uri("/v3/api-docs/" + group).exchange().getResponse().getContentAsString());
	}

	private static JsonNode schema(JsonNode spec, String name) {
		JsonNode schema = spec.path("components").path("schemas").path(name);
		assertThat(schema.isObject()).as(name).isTrue();
		return schema;
	}

	/** Tên các schema mà phần {@code part} của mọi endpoint dùng tới, kể cả kiểu lồng bên trong. */
	private static Set<String> reachable(JsonNode spec, String part) {
		Set<String> names = new HashSet<>();
		spec.path("paths").forEach(path -> path.forEach(operation -> collect(spec, operation.path(part), names)));
		return names;
	}

	private static void collect(JsonNode spec, JsonNode node, Set<String> names) {
		String ref = node.path("$ref").asString("");
		if (ref.startsWith(REF_PREFIX) && names.add(ref.substring(REF_PREFIX.length()))) {
			collect(spec, schema(spec, ref.substring(REF_PREFIX.length())), names);
		}
		node.forEach(child -> collect(spec, child, names));
	}

	/** Mảng chuỗi, hoặc một chuỗi đơn. */
	private static Set<String> strings(JsonNode node) {
		Set<String> values = new HashSet<>();
		if (node.isString()) {
			values.add(node.asString());
		}
		node.forEach(value -> values.add(value.asString()));
		return values;
	}

}
