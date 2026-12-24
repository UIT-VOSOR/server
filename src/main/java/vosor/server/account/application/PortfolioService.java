package vosor.server.account.application;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import vosor.server.account.application.OrganizationPortfolio.WarningEntry;
import vosor.server.account.application.port.FieldRepository;
import vosor.server.account.application.port.PortfolioRepository;
import vosor.server.account.application.port.PortfolioRepository.FieldItem;
import vosor.server.account.application.port.PortfolioRepository.PortfolioData;
import vosor.server.common.BusinessException;
import vosor.server.common.FileCategory;
import vosor.server.common.FileStorage;
import vosor.server.common.FileStorage.UploadTicket;
import vosor.server.common.ResourceNotFoundException;

/** Cập nhật (UC04) và xem (UC06) portfolio của tổ chức. */
@Service
public class PortfolioService {

	private static final Logger log = LoggerFactory.getLogger(PortfolioService.class);

	private final PortfolioRepository portfolios;

	private final FieldRepository fields;

	private final FileStorage files;

	private final TransactionTemplate transactions;

	PortfolioService(PortfolioRepository portfolios, FieldRepository fields, FileStorage files,
			TransactionTemplate transactions) {
		this.portfolios = portfolios;
		this.fields = fields;
		this.files = files;
		this.transactions = transactions;
	}

	/** Portfolio công khai; tài khoản chưa xác thực email được coi là không tồn tại (quyết định 24/12/2026, #25). */
	@Transactional(readOnly = true)
	public OrganizationPortfolio get(long accountId) {
		PortfolioData data = portfolios.find(accountId)
				.orElseThrow(() -> new ResourceNotFoundException("tổ chức", accountId));
		Instant now = Instant.now();
		List<WarningEntry> warnings = portfolios.findWarnings(accountId).stream()
				.map(warning -> new WarningEntry(warning.message(), warning.startedAt(), warning.endsAt(),
						warning.isActive(now)))
				.toList();
		String logoKey = data.logoKey();
		return new OrganizationPortfolio(data, logoKey != null ? files.createDownloadUrl(logoKey, null) : null,
				warnings);
	}

	@Transactional(readOnly = true)
	public List<FieldItem> listFields() {
		return fields.findAll();
	}

	@Transactional
	public void updateVolunteer(long accountId, String name, OrganizationContact contact, VolunteerDetails details,
			Set<Long> fieldIds) {
		requireFields(fieldIds);
		portfolios.updateVolunteer(accountId, name.strip(), contact, details, fieldIds, Instant.now());
	}

	@Transactional
	public void updateSponsor(long accountId, String name, OrganizationContact contact, SponsorDetails details,
			Set<Long> fieldIds) {
		requireFields(fieldIds);
		try {
			portfolios.updateSponsor(accountId, name.strip(), contact, details, fieldIds, Instant.now());
		}
		catch (DataIntegrityViolationException ex) {
			if (String.valueOf(ex.getMessage()).contains("sponsor_portfolios_tax_code_key")) {
				// MSG 18
				throw new BusinessException(HttpStatus.CONFLICT, "TAX_CODE_TAKEN", "Mã số thuế đã được sử dụng.");
			}
			throw ex;
		}
	}

	public UploadTicket createLogoUpload(long accountId, String contentType, long size) {
		return files.createUpload(FileCategory.LOGO, accountId, contentType, size);
	}

	/** Dùng file vừa tải lên làm logo và xóa logo cũ. Gọi kho file ngoài giao dịch. */
	public void changeLogo(long accountId, String uploadKey) {
		String logoKey = files.confirmUpload(FileCategory.LOGO, accountId, uploadKey);
		try {
			replaceLogo(accountId, logoKey);
		}
		catch (RuntimeException ex) {
			deleteQuietly(logoKey);
			throw ex;
		}
	}

	public void removeLogo(long accountId) {
		replaceLogo(accountId, null);
	}

	private void replaceLogo(long accountId, @Nullable String logoKey) {
		String previous = transactions
				.execute(status -> portfolios.replaceLogo(accountId, logoKey, Instant.now()));
		if (previous != null) {
			deleteQuietly(previous);
		}
	}

	/** File thừa không ảnh hưởng người dùng, nên lỗi xóa chỉ ghi log. */
	private void deleteQuietly(String key) {
		try {
			files.delete(key);
		}
		catch (RuntimeException ex) {
			log.warn("Không xóa được logo cũ {}", key, ex);
		}
	}

	private void requireFields(Set<Long> fieldIds) {
		if (!fields.allExist(fieldIds)) {
			throw new BusinessException(HttpStatus.BAD_REQUEST, "FIELD_NOT_FOUND",
					"Lĩnh vực không còn trong danh mục. Vui lòng chọn lại.");
		}
	}

}
