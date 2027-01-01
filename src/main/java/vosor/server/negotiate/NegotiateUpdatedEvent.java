package vosor.server.negotiate;

import java.util.UUID;

/**
 * Một bên vừa cập nhật nội dung Negotiate; dùng để tạo thông báo {@code NEGOTIATE_UPDATE} cho đối tác.
 *
 * @param changeId riêng cho mỗi lần cập nhật
 */
public record NegotiateUpdatedEvent(UUID changeId, long negotiateId, long proposalId, long partnerAccountId,
		Change change) {

	public enum Change {

		/** Sponsor đặt hạn hoàn tất (UC50). */
		COMPLETION_DEADLINE,

		/** Một bên tải lên hợp đồng bản mềm (UC54). */
		CONTRACT,

		/** Volunteer cập nhật người đại diện nhận tiền (UC45). */
		PAYMENT_RECIPIENT,

		/** Một bên thêm, sửa hoặc xóa mục checklist (UC56). */
		CHECKLIST

	}

}
