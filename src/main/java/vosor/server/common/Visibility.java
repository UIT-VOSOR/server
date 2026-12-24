package vosor.server.common;

/** Quyền xem của bài đăng và phiên Present (BR05). */
public enum Visibility {

	/** Mọi người, kể cả Khách. */
	PUBLIC,

	/** Tổ chức đang có tick xanh Verified, và chủ bài. */
	VERIFIED_ONLY,

	/** Chỉ chủ bài. */
	ONLY_ME

}
