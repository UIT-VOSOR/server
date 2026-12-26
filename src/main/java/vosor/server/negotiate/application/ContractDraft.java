package vosor.server.negotiate.application;

import java.time.Instant;

/**
 * Hợp đồng bản mềm hiện tại của một Negotiate (BR27).
 *
 * @param fileKey khóa trong kho file, không trả cho client
 */
public record ContractDraft(long negotiateId, String fileKey, String fileName, long uploadedByAccountId,
		Instant uploadedAt) {
}
