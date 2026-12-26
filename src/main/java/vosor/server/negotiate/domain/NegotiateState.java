package vosor.server.negotiate.domain;

import vosor.server.common.UserRole;
import vosor.server.negotiate.NegotiateDecision;
import vosor.server.negotiate.NegotiateStatus;

/**
 * Máy trạng thái Negotiate (AD-05): trạng thái và lựa chọn của hai bên. Lựa chọn chỉ đổi được khi {@code PENDING}, nên
 * khi rời {@code PENDING} thì hai lựa chọn được giữ nguyên.
 */
public record NegotiateState(NegotiateStatus status, NegotiateDecision volunteerDecision,
		NegotiateDecision sponsorDecision) {

	public NegotiateDecision decisionOf(UserRole side) {
		return switch (side) {
			case VOLUNTEER -> volunteerDecision;
			case SPONSOR -> sponsorDecision;
			case ADMIN -> throw notAParty();
		};
	}

	/** Hai bên cùng chọn Ký thì {@code SIGNED}, cùng chọn Hủy thì {@code CANCEL} (BR10, BR28). */
	public NegotiateState decide(UserRole side, NegotiateDecision decision) {
		if (status != NegotiateStatus.PENDING) {
			throw new IllegalStateException("Lựa chọn đã bị khóa ở trạng thái " + status);
		}
		NegotiateState decided = switch (side) {
			case VOLUNTEER -> new NegotiateState(status, decision, sponsorDecision);
			case SPONSOR -> new NegotiateState(status, volunteerDecision, decision);
			case ADMIN -> throw notAParty();
		};
		if (decided.volunteerDecision != decided.sponsorDecision) {
			return decided;
		}
		return switch (decision) {
			case SIGN -> decided.moveTo(NegotiateStatus.SIGNED);
			case CANCEL -> decided.moveTo(NegotiateStatus.CANCEL);
			case NONE -> decided;
		};
	}

	/** Hoàn tác lựa chọn Ký của cả hai bên, giữ nguyên lựa chọn Hủy (BR28). */
	public NegotiateState withoutSign() {
		return new NegotiateState(status, withoutSign(volunteerDecision), withoutSign(sponsorDecision));
	}

	private static NegotiateDecision withoutSign(NegotiateDecision decision) {
		return decision == NegotiateDecision.SIGN ? NegotiateDecision.NONE : decision;
	}

	/** Mọi chuyển trạng thái đều qua đây. */
	public NegotiateState moveTo(NegotiateStatus next) {
		if (!status.canBecome(next)) {
			throw new IllegalStateException("Không thể chuyển Negotiate từ %s sang %s".formatted(status, next));
		}
		return new NegotiateState(next, volunteerDecision, sponsorDecision);
	}

	private static IllegalArgumentException notAParty() {
		return new IllegalArgumentException("Quản trị viên không phải một bên của Negotiate");
	}

}
