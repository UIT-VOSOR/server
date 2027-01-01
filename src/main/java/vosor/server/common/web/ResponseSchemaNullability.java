package vosor.server.common.web;

import java.lang.reflect.RecordComponent;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverter;
import io.swagger.v3.core.converter.ModelConverterContext;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.media.JsonSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import org.jspecify.annotations.Nullable;
import org.springdoc.core.customizers.GlobalOpenApiCustomizer;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JavaType;

/**
 * Khai báo {@code required} và null cho schema của response, suy ra từ {@code @Nullable} trên record component.
 *
 * <p>JSON luôn có đủ các khóa, kể cả khi giá trị là null, nên mọi trường của response đều nằm trong {@code required};
 * trường {@code @Nullable} thì kiểu cho phép thêm {@code null}. Nếu sau này dùng {@code @JsonInclude} để lược bỏ khóa
 * null thì phải sửa lại ở đây.
 *
 * <p>Schema của request không bị đổi: {@code required} của request suy ra từ Bean Validation.
 */
@Component
class ResponseSchemaNullability implements ModelConverter, GlobalOpenApiCustomizer {

	private static final String SCHEMA_REF_PREFIX = "#/components/schemas/";

	private static final String NULL_TYPE = "null";

	/**
	 * Tên schema → record sinh ra nó, ghi lại khi swagger-core dựng schema. Là static vì swagger-core giữ converter dùng
	 * chung cho cả JVM: khi test nạp nhiều context, {@link #resolve} có thể chạy trên bean của context khác.
	 */
	private static final Map<String, Class<?>> RECORDS = new ConcurrentHashMap<>();

	@Override
	public @Nullable Schema<?> resolve(AnnotatedType type, ModelConverterContext context,
			Iterator<ModelConverter> chain) {
		Schema<?> schema = chain.hasNext() ? chain.next().resolve(type, context, chain) : null;
		if (schema != null && type.getType() != null) {
			JavaType javaType = Json.mapper().constructType(type.getType());
			String name = schema.get$ref() != null ? schemaName(schema.get$ref()) : schema.getName();
			if (name != null && javaType.getRawClass().isRecord()) {
				RECORDS.put(name, javaType.getRawClass());
			}
		}
		return schema;
	}

	@Override
	public void customise(OpenAPI openApi) {
		if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) {
			return;
		}
		Map<String, Schema> schemas = openApi.getComponents().getSchemas();
		for (String name : responseSchemas(openApi, schemas)) {
			Class<?> type = RECORDS.get(name);
			Schema<?> schema = schemas.get(name);
			if (type != null && schema.getProperties() != null) {
				describe(schema, type);
			}
		}
	}

	private static void describe(Schema<?> schema, Class<?> type) {
		Map<String, Schema> properties = schema.getProperties();
		for (RecordComponent component : type.getRecordComponents()) {
			String name = propertyName(component);
			Schema<?> property = properties.get(name);
			if (property == null) {
				continue;
			}
			if (schema.getRequired() == null || !schema.getRequired().contains(name)) {
				schema.addRequiredItem(name);
			}
			if (component.getAnnotatedType().isAnnotationPresent(Nullable.class)) {
				properties.put(name, nullable(property));
			}
		}
	}

	private static String propertyName(RecordComponent component) {
		JsonProperty annotation = component.getAccessor().getAnnotation(JsonProperty.class);
		return annotation != null && !annotation.value().isEmpty() ? annotation.value() : component.getName();
	}

	@SuppressWarnings({ "unchecked", "rawtypes" })
	private static Schema<?> nullable(Schema<?> property) {
		if (property.get$ref() != null) {
			Schema<?> wrapper = new JsonSchema();
			wrapper.setDescription(property.getDescription());
			wrapper.setAnyOf(List.of(new JsonSchema().$ref(property.get$ref()), new JsonSchema().types(Set.of(NULL_TYPE))));
			return wrapper;
		}
		if (property.getTypes() == null && property.getType() != null) {
			property.addType(property.getType());
		}
		property.addType(NULL_TYPE);
		// Theo JSON Schema, enum không liệt kê null thì null vẫn không hợp lệ
		if (property.getEnum() != null && !property.getEnum().contains(null)) {
			((Schema) property).addEnumItemObject(null);
		}
		return property;
	}

	/** Các schema dùng trong response, kể cả kiểu lồng bên trong. */
	private static Set<String> responseSchemas(OpenAPI openApi, Map<String, Schema> schemas) {
		Set<String> names = new HashSet<>();
		Deque<Schema<?>> pending = new ArrayDeque<>();
		openApi.getPaths().values().stream()
				.flatMap(path -> path.readOperations().stream())
				.filter(operation -> operation.getResponses() != null)
				.flatMap(operation -> operation.getResponses().values().stream())
				.filter(response -> response.getContent() != null)
				.flatMap(response -> response.getContent().values().stream())
				.map(MediaType::getSchema)
				.forEach(schema -> add(pending, schema));
		while (!pending.isEmpty()) {
			Schema<?> schema = pending.pop();
			if (schema.get$ref() != null) {
				String name = schemaName(schema.get$ref());
				if (schemas.containsKey(name) && names.add(name)) {
					pending.push(schemas.get(name));
				}
			}
			add(pending, schema.getItems());
			if (schema.getAdditionalProperties() instanceof Schema<?> values) {
				pending.push(values);
			}
			if (schema.getProperties() != null) {
				schema.getProperties().values().forEach(property -> add(pending, property));
			}
			addAll(pending, schema.getAllOf());
			addAll(pending, schema.getAnyOf());
			addAll(pending, schema.getOneOf());
		}
		return names;
	}

	private static void addAll(Deque<Schema<?>> pending, @Nullable List<Schema> schemas) {
		if (schemas != null) {
			schemas.forEach(schema -> add(pending, schema));
		}
	}

	private static void add(Deque<Schema<?>> pending, @Nullable Schema<?> schema) {
		if (schema != null) {
			pending.push(schema);
		}
	}

	private static String schemaName(String ref) {
		return ref.substring(ref.startsWith(SCHEMA_REF_PREFIX) ? SCHEMA_REF_PREFIX.length() : 0);
	}

}
