package vosor.server.common;

/** Hai vùng đăng nhập tách biệt (C-SCO-03), mỗi vùng có endpoint và cookie riêng. */
public enum SessionRealm {

	/** Tổ chức (Volunteer, Sponsor) trên Web client và Mobile app. */
	ORGANIZATION,

	/** Quản trị viên trên Web admin. */
	ADMIN

}
