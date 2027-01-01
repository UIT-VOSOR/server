package vosor.server.common;

import org.jspecify.annotations.Nullable;

/**
 * Quyền SUBSCRIBE một loại đích STOMP {@code /topic/<topic>/<id>}. Module sở hữu dữ liệu của đích cài đặt thành bean;
 * loại đích không có bean nào nhận thì mọi SUBSCRIBE đều bị từ chối.
 */
public interface TopicAccess {

	/** Tên loại đích, chữ thường và dấu gạch ngang, ví dụ {@code conversations}. */
	String topic();

	/**
	 * Gọi ở mỗi SUBSCRIBE, phải đọc dữ liệu hiện hành.
	 *
	 * @param user người dùng vừa được đọc lại từ CSDL, không bị chặn; {@code null} là Khách
	 */
	boolean canSubscribe(long id, @Nullable AuthenticatedUser user);

}
