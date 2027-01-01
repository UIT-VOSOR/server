package vosor.server.negotiate.application;

import java.math.BigDecimal;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;

import vosor.server.common.BusinessException;
import vosor.server.common.TextInput;

/**
 * Nội dung một mục checklist do hai bên nhập (UC56-BR2): khoản hiện kim chỉ có số tiền, hiện vật chỉ có số lượng và đơn
 * vị. Dữ liệu thừa bị từ chối, không âm thầm bỏ.
 */
public record ChecklistContent(ChecklistItem.Type type, String description, @Nullable BigDecimal amount,
		@Nullable Integer quantity, @Nullable String unit) {

	public ChecklistContent {
		description = description.strip();
		unit = TextInput.blankToNull(unit);
		amount = amount != null ? amount.setScale(0) : null;
		boolean valid = switch (type) {
			case CASH -> amount != null && quantity == null && unit == null;
			case IN_KIND -> quantity != null && amount == null;
		};
		if (!valid) {
			throw new BusinessException(HttpStatus.BAD_REQUEST, "CHECKLIST_VALUE_MISMATCH",
					"Khoản hiện kim cần số tiền và chỉ có số tiền; hiện vật cần số lượng và không có số tiền.");
		}
	}

	static ChecklistContent of(ChecklistItem item) {
		return new ChecklistContent(item.type(), item.description(), item.amount(), item.quantity(), item.unit());
	}

}
