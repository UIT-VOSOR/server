package vosor.server.common;

/**
 * Tiền tố đường dẫn REST dùng chung. Controller khai báo {@code @RequestMapping(ApiPaths.V1 + "/...")}.
 *
 * <p>API quản trị nằm dưới tiền tố riêng {@link #ADMIN_V1} để tách nhóm tài liệu OpenAPI và chỉ cho vai trò ADMIN.
 */
public final class ApiPaths {

	/** API cho Web client, Mobile app và AI Service. */
	public static final String V1 = "/api/v1";

	/** API quản trị (Web admin). */
	public static final String ADMIN_V1 = V1 + "/admin";

	private ApiPaths() {
	}

}
