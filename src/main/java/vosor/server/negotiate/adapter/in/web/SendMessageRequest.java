package vosor.server.negotiate.adapter.in.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

record SendMessageRequest(
		@NotBlank(message = "Vui lòng nhập nội dung tin nhắn")
		@Size(max = SendMessageRequest.MAX_LENGTH, message = "Tin nhắn không được vượt quá {max} ký tự")
		String content) {

	static final int MAX_LENGTH = 2000;

	/** Nội dung chat là riêng tư, không để lọt vào log. */
	@Override
	public String toString() {
		return "SendMessageRequest[]";
	}

}
