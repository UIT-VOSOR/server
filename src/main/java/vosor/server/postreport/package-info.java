/**
 * Post-report: Form Builder, đánh giá, minh chứng.
 *
 * <p>TableGroup `Negotiate_Post_Report` trong ERD. Bảng do module này sở hữu, module khác không được truy cập trực tiếp: post_reports, review_forms, review_questions, review_submissions, review_answers, post_report_evidences.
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
@ApplicationModule(displayName = "Post-report")
package vosor.server.postreport;

import org.springframework.modulith.ApplicationModule;
