package vosor.server.account.application;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.account.FieldUsage;
import vosor.server.account.FieldUsage.UsageCount;
import vosor.server.account.application.port.FieldRepository;
import vosor.server.account.application.port.PortfolioRepository.FieldItem;
import vosor.server.common.BusinessException;
import vosor.server.common.ResourceNotFoundException;
import vosor.server.common.TextInput;

/** Quản trị viên quản lý danh mục lĩnh vực (UC64, BR04). Người sửa, xóa chỉ lưu trong log (quyết định D-09). */
@Service
public class FieldManagementService {

	private static final Logger log = LoggerFactory.getLogger(FieldManagementService.class);

	private static final UsageCount UNUSED = new UsageCount(0, 0);

	private final FieldRepository fields;

	private final FieldUsage usage;

	FieldManagementService(FieldRepository fields, FieldUsage usage) {
		this.fields = fields;
		this.usage = usage;
	}

	@Transactional(readOnly = true)
	public List<ManagedField> list() {
		Map<Long, Long> organizations = fields.countOrganizations();
		Map<Long, UsageCount> attachments = usage.countByField();
		return fields.findAll().stream().map(field -> {
			UsageCount count = attachments.getOrDefault(field.id(), UNUSED);
			return new ManagedField(field, organizations.getOrDefault(field.id(), 0L), count.proposals(),
					count.packages());
		}).toList();
	}

	@Transactional
	public FieldItem create(String name, @Nullable String description, long adminId) {
		FieldItem field = rejectDuplicateName(
				() -> fields.create(name.strip(), TextInput.blankToNull(description), adminId));
		logChange("create", adminId, field.id(), null, field.name());
		return field;
	}

	@Transactional
	public FieldItem update(long fieldId, String name, @Nullable String description, long adminId) {
		FieldItem previous = lock(fieldId);
		FieldItem field = new FieldItem(fieldId, name.strip(), TextInput.blankToNull(description));
		rejectDuplicateName(() -> {
			fields.update(field);
			return field;
		});
		logChange("update", adminId, fieldId, previous.name(), field.name());
		return field;
	}

	/** Khóa ngoại quyết định lĩnh vực còn được dùng hay không, nên không sót tổ chức vừa chọn lĩnh vực này. */
	@Transactional
	public void delete(long fieldId, long adminId) {
		FieldItem previous = lock(fieldId);
		try {
			fields.delete(fieldId);
		}
		catch (DataIntegrityViolationException ex) {
			// MSG 39
			throw new BusinessException(HttpStatus.CONFLICT, "FIELD_IN_USE",
					"Không thể xóa vì lĩnh vực đang được sử dụng.");
		}
		logChange("delete", adminId, fieldId, previous.name(), null);
	}

	private FieldItem lock(long fieldId) {
		return fields.lock(fieldId).orElseThrow(() -> new ResourceNotFoundException("lĩnh vực", fieldId));
	}

	private static FieldItem rejectDuplicateName(Supplier<FieldItem> write) {
		try {
			return write.get();
		}
		catch (DuplicateKeyException ex) {
			// MSG 38
			throw new BusinessException(HttpStatus.CONFLICT, "FIELD_NAME_TAKEN", "Tên lĩnh vực đã tồn tại.");
		}
	}

	private static void logChange(String action, long adminId, long fieldId, @Nullable String oldName,
			@Nullable String newName) {
		log.atInfo().addKeyValue("event", "field_changed").addKeyValue("action", action)
				.addKeyValue("admin_id", adminId).addKeyValue("field_id", fieldId)
				.addKeyValue("old_name", oldName).addKeyValue("new_name", newName)
				.log("Quản trị viên {} {} lĩnh vực {}: {} -> {}", adminId, action, fieldId, oldName, newName);
	}

	/** Lĩnh vực kèm số tổ chức, Proposal, Package đang dùng (UC64-BR1). */
	public record ManagedField(FieldItem field, long organizations, long proposals, long packages) {
	}

}
