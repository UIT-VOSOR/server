package vosor.server.marketplace;

/** Chiều của yêu cầu giữa Proposal P và Sponsor S (BR20). */
public enum RequestDirection {

	/** P → S, do Volunteer gửi (UC19). */
	APPLY,

	/** S → P, do Sponsor gửi (UC21). */
	INTEREST;

	public RequestDirection opposite() {
		return this == APPLY ? INTEREST : APPLY;
	}

}
