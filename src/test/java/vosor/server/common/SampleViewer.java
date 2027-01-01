package vosor.server.common;

/** Các loại người xem dùng trong test quyền xem. */
enum SampleViewer {

	GUEST, UNVERIFIED, VERIFIED, WARNED_VERIFIED, OWNER_UNVERIFIED, OWNER_VERIFIED, BLOCKED_VERIFIED, BLOCKED_OWNER,
	ADMIN;

	Viewer viewer(long ownerId, long otherId) {
		return Viewer.of(switch (this) {
			case GUEST -> null;
			case UNVERIFIED -> organization(otherId, AccountStatus.NORMAL, false);
			case VERIFIED -> organization(otherId, AccountStatus.NORMAL, true);
			case WARNED_VERIFIED -> organization(otherId, AccountStatus.WARNED, true);
			case OWNER_UNVERIFIED -> organization(ownerId, AccountStatus.NORMAL, false);
			case OWNER_VERIFIED -> organization(ownerId, AccountStatus.NORMAL, true);
			case BLOCKED_VERIFIED -> organization(otherId, AccountStatus.BLOCKED, true);
			case BLOCKED_OWNER -> organization(ownerId, AccountStatus.BLOCKED, true);
			case ADMIN -> new AuthenticatedUser(ownerId, UserRole.ADMIN, null, false, 1);
		});
	}

	private static AuthenticatedUser organization(long id, AccountStatus status, boolean verified) {
		return new AuthenticatedUser(id, UserRole.SPONSOR, status, verified, 1);
	}

}
