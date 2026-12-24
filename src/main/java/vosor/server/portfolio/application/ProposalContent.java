package vosor.server.portfolio.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;

import vosor.server.common.BusinessException;
import vosor.server.common.TextInput;
import vosor.server.portfolio.ScaleLevel;

/** Nội dung Proposal do Volunteer nhập (UC10-BR2). */
public record ProposalContent(String name, @Nullable String description, Set<Long> fieldIds,
		@Nullable Integer participantCount, @Nullable ScaleLevel scaleLevel, @Nullable String location,
		LocalDate startDate, @Nullable LocalDate endDate, @Nullable BigDecimal requiredBudget,
		@Nullable String offeredBenefits, List<CustomField> customFields) {

	public ProposalContent {
		name = name.strip();
		description = TextInput.blankToNull(description);
		fieldIds = Set.copyOf(fieldIds);
		location = TextInput.blankToNull(location);
		offeredBenefits = TextInput.blankToNull(offeredBenefits);
		customFields = CustomField.normalize(customFields);
		if (endDate != null && endDate.isBefore(startDate)) {
			// MSG 23
			throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_DATE_RANGE",
					"Ngày kết thúc phải bằng hoặc sau ngày bắt đầu.");
		}
	}

}
