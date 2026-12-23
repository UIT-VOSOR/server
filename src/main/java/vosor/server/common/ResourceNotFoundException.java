package vosor.server.common;

import org.springframework.http.HttpStatus;

/**
 * Không tìm thấy đối tượng (hoặc người dùng không được phép biết đối tượng tồn tại) – trả về 404.
 */
public class ResourceNotFoundException extends BusinessException {

	public ResourceNotFoundException(String resource, Object id) {
		super(HttpStatus.NOT_FOUND, "NOT_FOUND", "Không tìm thấy %s với id %s".formatted(resource, id));
	}

}
