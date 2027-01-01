package vosor.server.negotiate.adapter.in.web;

import java.net.URI;

import io.swagger.v3.oas.annotations.media.Schema;

record ContractDownloadResponse(@Schema(description = "URL tạm thời, hạn 5 phút; không lưu lại") URI url) {

	/** URL có chữ ký là bí mật tạm thời, không để lọt vào log. */
	@Override
	public String toString() {
		return "ContractDownloadResponse[]";
	}

}
