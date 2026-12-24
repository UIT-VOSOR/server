package vosor.server.common.mail;

/** Email đã dựng xong, gồm bản văn bản thuần và bản HTML cùng nội dung. */
record RenderedEmail(String subject, String text, String html) {

	/** Nội dung có thể chứa link kèm token. */
	@Override
	public String toString() {
		return "RenderedEmail[subject=%s]".formatted(subject);
	}

}
