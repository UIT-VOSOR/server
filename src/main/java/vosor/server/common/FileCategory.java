package vosor.server.common;

/** Loại file tổ chức được tải lên (C-INT-04); quyết định định dạng và dung lượng cho phép. */
public enum FileCategory {

	/** Logo trên portfolio (UC04): JPG/PNG, tối đa 5MB. */
	LOGO,

	/** Ảnh minh chứng trả quyền lợi (UC33): JPG/PNG, tối đa 5MB. */
	EVIDENCE,

	/** Hợp đồng bản mềm (UC54): PDF/DOCX, tối đa 10MB. */
	CONTRACT

}
