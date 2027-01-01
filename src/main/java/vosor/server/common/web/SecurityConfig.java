package vosor.server.common.web;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.web.filter.CorsFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import vosor.server.common.ApiPaths;
import vosor.server.common.RateLimiter;
import vosor.server.common.SessionAuthenticator;
import vosor.server.common.SessionCookies;
import vosor.server.common.UserRole;

/**
 * Bảo mật lớp API: CORS, xác thực bằng token phiên ({@link SessionAuthenticationFilter}), phân vùng đường dẫn và lỗi
 * 401/403 dạng {@code ProblemDetail}.
 *
 * <p>Mặc định mọi endpoint cần một vai trò, nên tài khoản bị chặn (không có vai trò) bị từ chối. Endpoint cho Khách
 * phải được khai báo {@code permitAll} ở đây. Vai trò cụ thể và quyền sở hữu kiểm tra ở từng module, xem
 * {@link vosor.server.common.AuthenticatedUser}.
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
@EnableConfigurationProperties({ SessionCookieProperties.class, ClientIpProperties.class })
class SecurityConfig {

	private static final String[] ALL_ROLES = { UserRole.VOLUNTEER.name(), UserRole.SPONSOR.name(),
			UserRole.ADMIN.name() };

	@Bean
	SecurityFilterChain apiSecurityFilterChain(HttpSecurity http, ProblemDetailSecurityHandler problemHandler,
			SessionAuthenticator authenticator, SessionCookies cookies, ClientIpResolver clientIps,
			RateLimiter rateLimiter,
			@Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
		http
				.cors(Customizer.withDefaults())
				// Không dùng CSRF token: cookie phiên là SameSite=Lax, và CorsFilter từ chối (403) mọi request có Origin
				// ngoài vosor.cors.allowed-origins, kể cả từ tên miền con khác của brakenull.dev. Điều kiện đi kèm: GET
				// không được thay đổi dữ liệu.
				.csrf(csrf -> csrf.disable())
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.formLogin(form -> form.disable())
				.httpBasic(basic -> basic.disable())
				.logout(logout -> logout.disable())
				// Trước cả CorsFilter, để preflight gọi thẳng Railway cũng bị từ chối
				.addFilterBefore(new OriginGuardFilter(clientIps, exceptionResolver), CorsFilter.class)
				.addFilterBefore(new SessionAuthenticationFilter(authenticator, cookies),
						AnonymousAuthenticationFilter.class)
				.addFilterBefore(new RequestGuardFilter(clientIps, rateLimiter, exceptionResolver),
						AnonymousAuthenticationFilter.class)
				.exceptionHandling(exceptions -> exceptions
						.authenticationEntryPoint(problemHandler)
						.accessDeniedHandler(problemHandler))
				.authorizeHttpRequests(auth -> auth
						.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
						.requestMatchers("/error").permitAll()
						// WebSocket mở cho cả Khách; xác thực ở frame CONNECT, không dùng cookie (StompAccessInterceptor)
						.requestMatchers(HttpMethod.GET, "/ws").permitAll()
						// Healthcheck của Docker/nền tảng triển khai; endpoint actuator khác (metrics) chỉ cho ADMIN
						.requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
						.requestMatchers("/actuator/**").hasRole("ADMIN")
						// Đăng xuất mở cho cả phiên đã hết hạn, để trình duyệt luôn xóa được cookie HttpOnly
						.requestMatchers(HttpMethod.POST,
								ApiPaths.V1 + "/auth/login", ApiPaths.V1 + "/auth/logout",
								ApiPaths.ADMIN_V1 + "/auth/login", ApiPaths.ADMIN_V1 + "/auth/logout").permitAll()
						// Đăng ký, xác thực email, quên mật khẩu (UC01, UC03)
						.requestMatchers(HttpMethod.POST,
								ApiPaths.V1 + "/auth/register", ApiPaths.V1 + "/auth/verify-email",
								ApiPaths.V1 + "/auth/resend-verification",
								ApiPaths.V1 + "/auth/forgot-password", ApiPaths.V1 + "/auth/reset-password",
								ApiPaths.V1 + "/auth/reset-password/check").permitAll()
						// Portfolio công khai và danh mục lĩnh vực (BR15, UC06)
						.requestMatchers(HttpMethod.GET,
								ApiPaths.V1 + "/organizations/*", ApiPaths.V1 + "/fields").permitAll()
						// Proposal, Package của tổ chức (UC06)
						.requestMatchers(HttpMethod.GET,
								ApiPaths.V1 + "/organizations/*/proposals", ApiPaths.V1 + "/proposals/*",
								ApiPaths.V1 + "/organizations/*/packages", ApiPaths.V1 + "/packages/*").permitAll()
						// Kết quả Post-report của tổ chức (UC06, BR12)
						.requestMatchers(HttpMethod.GET, ApiPaths.V1 + "/organizations/*/post-reports").permitAll()
						// Marketplace: Khách xem bài Công khai (BR15, UC07, UC08)
						.requestMatchers(HttpMethod.GET, ApiPaths.V1 + "/posts", ApiPaths.V1 + "/posts/*").permitAll()
						// Callback thanh toán: xác thực bằng chữ ký trong nội dung (UC30)
						.requestMatchers(HttpMethod.POST, ApiPaths.V1 + "/payments/zalopay/callback").permitAll()
						// Tài khoản bị chặn vẫn xem được trạng thái của mình
						.requestMatchers(HttpMethod.GET, ApiPaths.V1 + "/auth/me").authenticated()
						// Tài khoản bị chặn vẫn đọc được thông báo, để biết mình bị chặn và lý do (quyết định D-17)
						.requestMatchers(ApiPaths.V1 + "/me/notifications", ApiPaths.V1 + "/me/notifications/**")
						.authenticated()
						.requestMatchers(ApiPaths.ADMIN_V1 + "/**").hasRole("ADMIN")
						.anyRequest().hasAnyRole(ALL_ROLES));
		return http.build();
	}

}
