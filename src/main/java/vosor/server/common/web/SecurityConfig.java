package vosor.server.common.web;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

import vosor.server.common.ApiPaths;

/**
 * Khung bảo mật cho lớp API: CORS, phân vùng đường dẫn và lỗi 401/403 dạng {@code ProblemDetail}.
 *
 * <p>Cơ chế đăng nhập/token và phân quyền chi tiết thuộc issue #15 và sẽ được bổ sung vào chuỗi filter này.
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
class SecurityConfig {

	@Bean
	SecurityFilterChain apiSecurityFilterChain(HttpSecurity http, ProblemDetailSecurityHandler problemHandler) {
		http
				.cors(Customizer.withDefaults())
				// API không dùng session; chống CSRF cho cookie xác thực sẽ được xử lý cùng cơ chế token (#15)
				.csrf(csrf -> csrf.disable())
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.formLogin(form -> form.disable())
				.httpBasic(basic -> basic.disable())
				.exceptionHandling(exceptions -> exceptions
						.authenticationEntryPoint(problemHandler)
						.accessDeniedHandler(problemHandler))
				.authorizeHttpRequests(auth -> auth
						.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
						.requestMatchers("/error").permitAll()
						// Healthcheck của Docker/nền tảng triển khai; endpoint actuator khác (metrics) chỉ cho ADMIN
						.requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
						.requestMatchers("/actuator/**").hasRole("ADMIN")
						.requestMatchers(ApiPaths.ADMIN_V1 + "/**").hasRole("ADMIN")
						.anyRequest().authenticated());
		return http.build();
	}

}
