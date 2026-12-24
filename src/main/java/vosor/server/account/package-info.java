/**
 * Tài khoản: đăng ký, đăng nhập, portfolio, lĩnh vực, xác minh, cảnh cáo, chặn.
 *
 * <p>TableGroup `Portfolio_Account` trong ERD. Bảng do module này sở hữu, module khác không được truy cập trực tiếp: admins, accounts, auth_tokens, login_sessions, volunteer_portfolios, sponsor_portfolios, fields, account_fields, verification_requests, verification_revocations, warnings, account_blocks.
 *
 * <p>Package gốc là API công khai (interface dịch vụ, DTO, sự kiện); mọi sub-package là internal. Bên trong module
 * theo Clean Architecture, phụ thuộc chỉ hướng vào trong (kiểm tra bởi {@code LayeredArchitectureTests}):
 * <ul>
 * <li>{@code domain}: entity, value object, quy tắc nghiệp vụ, máy trạng thái; không phụ thuộc Spring, JPA.</li>
 * <li>{@code application}: use case, port vào/ra, ranh giới giao dịch, cài API công khai; phụ thuộc {@code domain}.</li>
 * <li>{@code adapter.in}: REST controller, handler WAMP, listener sự kiện; chỉ gọi {@code application}.</li>
 * <li>{@code adapter.out}: repository JPA, dịch vụ ngoài, publisher sự kiện; cài port của {@code application}.</li>
 * </ul>
 */
@ApplicationModule(displayName = "Account")
package vosor.server.account;

import org.springframework.modulith.ApplicationModule;
