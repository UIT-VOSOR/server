package vosor.server.administration.adapter.in.web;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.jspecify.annotations.Nullable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import vosor.server.administration.application.StatisticsService;
import vosor.server.common.ApiPaths;

@RestController
@RequestMapping(ApiPaths.ADMIN_V1 + "/statistics")
@Tag(name = "Thống kê", description = "Số liệu hoạt động của nền tảng (UC40)")
class AdminStatisticsController {

	private final StatisticsService statistics;

	AdminStatisticsController(StatisticsService statistics) {
		this.statistics = statistics;
	}

	@GetMapping
	@Operation(summary = "Xem thống kê", description = """
			Ngày dạng yyyy-MM-dd, theo GMT+7, tính cả hai đầu. Bỏ trống to là hôm nay, bỏ trống from là 30 ngày tính \
			tới to. Mã lỗi: INVALID_DATE_RANGE (400).""")
	StatisticsResponse summarize(
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) @Nullable LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) @Nullable LocalDate to) {
		return StatisticsResponse.of(statistics.summarize(from, to));
	}

}
