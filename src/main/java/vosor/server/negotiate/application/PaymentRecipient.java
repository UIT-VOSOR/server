package vosor.server.negotiate.application;

/** Người đại diện nhận tiền của một Negotiate (BR08). Chỉ hai bên được xem. */
public record PaymentRecipient(String bankName, String accountNumber, String accountHolderName) {

	public PaymentRecipient {
		bankName = bankName.strip();
		accountNumber = accountNumber.strip();
		accountHolderName = accountHolderName.strip();
	}

	/** Thông tin ngân hàng không được lọt vào log. */
	@Override
	public String toString() {
		return "PaymentRecipient[]";
	}

}
