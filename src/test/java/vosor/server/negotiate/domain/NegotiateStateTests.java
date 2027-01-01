package vosor.server.negotiate.domain;

import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import vosor.server.common.UserRole;
import vosor.server.negotiate.NegotiateDecision;
import vosor.server.negotiate.NegotiateStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static vosor.server.negotiate.NegotiateStatus.CANCEL;
import static vosor.server.negotiate.NegotiateStatus.COMPLETE;
import static vosor.server.negotiate.NegotiateStatus.PENDING;
import static vosor.server.negotiate.NegotiateStatus.SIGNED;

/** Toàn bộ bảng chuyển trạng thái theo {@code negotiate-state.md} (#37). */
class NegotiateStateTests {

	private static final Map<NegotiateStatus, Set<NegotiateStatus>> ALLOWED = Map.of(PENDING, Set.of(SIGNED, CANCEL),
			SIGNED, Set.of(COMPLETE), CANCEL, Set.of(), COMPLETE, Set.of());

	@Test
	void onlyDiagramTransitionsAreAllowed() {
		for (NegotiateStatus from : NegotiateStatus.values()) {
			for (NegotiateStatus to : NegotiateStatus.values()) {
				NegotiateState state = new NegotiateState(from, NegotiateDecision.SIGN, NegotiateDecision.NONE);
				if (ALLOWED.get(from).contains(to)) {
					assertThat(state.moveTo(to))
							.isEqualTo(new NegotiateState(to, NegotiateDecision.SIGN, NegotiateDecision.NONE));
				}
				else {
					assertThatIllegalStateException().as("%s -> %s", from, to).isThrownBy(() -> state.moveTo(to));
				}
			}
		}
	}

	/** Mọi cặp lựa chọn; kết quả như nhau dù bên nào chọn sau. */
	@ParameterizedTest
	@CsvSource({ "NONE, NONE, PENDING", "NONE, SIGN, PENDING", "NONE, CANCEL, PENDING", "SIGN, NONE, PENDING",
			"SIGN, SIGN, SIGNED", "SIGN, CANCEL, PENDING", "CANCEL, NONE, PENDING", "CANCEL, SIGN, PENDING",
			"CANCEL, CANCEL, CANCEL" })
	void statusFollowsBothDecisions(NegotiateDecision volunteer, NegotiateDecision sponsor, NegotiateStatus status) {
		NegotiateState expected = new NegotiateState(status, volunteer, sponsor);

		assertThat(new NegotiateState(PENDING, volunteer, NegotiateDecision.NONE).decide(UserRole.SPONSOR, sponsor))
				.isEqualTo(expected);
		assertThat(new NegotiateState(PENDING, NegotiateDecision.NONE, sponsor).decide(UserRole.VOLUNTEER, volunteer))
				.isEqualTo(expected);
	}

	@ParameterizedTest
	@EnumSource(names = "PENDING", mode = EnumSource.Mode.EXCLUDE)
	void decisionsAreLockedAfterPending(NegotiateStatus status) {
		NegotiateState state = new NegotiateState(status, NegotiateDecision.SIGN, NegotiateDecision.SIGN);

		for (NegotiateDecision decision : NegotiateDecision.values()) {
			assertThatIllegalStateException().isThrownBy(() -> state.decide(UserRole.VOLUNTEER, decision));
		}
	}

	@Test
	void undoingSignKeepsCancelChoice() {
		assertThat(new NegotiateState(PENDING, NegotiateDecision.SIGN, NegotiateDecision.CANCEL).withoutSign())
				.isEqualTo(new NegotiateState(PENDING, NegotiateDecision.NONE, NegotiateDecision.CANCEL));
	}

	@Test
	void adminIsNotAParty() {
		NegotiateState state = new NegotiateState(PENDING, NegotiateDecision.NONE, NegotiateDecision.NONE);

		assertThatIllegalArgumentException().isThrownBy(() -> state.decide(UserRole.ADMIN, NegotiateDecision.CANCEL));
		assertThatIllegalArgumentException().isThrownBy(() -> state.decisionOf(UserRole.ADMIN));
	}

}
