package vosor.server.negotiate.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import vosor.server.negotiate.application.PaymentRecipient;

record PaymentRecipientRequest(
		@NotBlank(message = ValidationMessages.REQUIRED)
		@Size(max = 255, message = ValidationMessages.TOO_LONG)
		@Schema(description = "Ngân hàng") String bankName,
		@NotBlank(message = ValidationMessages.REQUIRED)
		@Size(max = 50, message = ValidationMessages.TOO_LONG)
		@Schema(description = "Số tài khoản") String accountNumber,
		@NotBlank(message = ValidationMessages.REQUIRED)
		@Size(max = 255, message = ValidationMessages.TOO_LONG)
		@Schema(description = "Tên chủ tài khoản, là cá nhân đại diện") String accountHolderName) {

	PaymentRecipient toRecipient() {
		return new PaymentRecipient(bankName, accountNumber, accountHolderName);
	}

	/** Thông tin ngân hàng không được lọt vào log. */
	@Override
	public String toString() {
		return "PaymentRecipientRequest[]";
	}

}
