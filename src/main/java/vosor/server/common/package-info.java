/**
 * Shared kernel: bảo mật, xử lý lỗi, lưu trữ file, email, scheduler. Mọi module đều được phụ thuộc vào module này.
 *
 * <p>Chỉ các kiểu ở package gốc này là API công khai; mọi sub-package là internal.
 */
@ApplicationModule(displayName = "Common")
package vosor.server.common;

import org.springframework.modulith.ApplicationModule;
