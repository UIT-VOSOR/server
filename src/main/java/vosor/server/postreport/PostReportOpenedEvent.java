package vosor.server.postreport;

/** Post-report của Negotiate vừa được mở (UC41-BR4); dùng để tạo thông báo {@code POST_REPORT_OPENED} cho hai bên. */
public record PostReportOpenedEvent(long postReportId, long negotiateId, long proposalId, long volunteerAccountId,
		long sponsorAccountId) {
}
