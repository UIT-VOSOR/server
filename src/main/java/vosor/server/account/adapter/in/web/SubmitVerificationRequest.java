package vosor.server.account.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

record SubmitVerificationRequest(@Schema(description = "Nội dung gửi kèm, tùy chọn") @Nullable String message) {
}
