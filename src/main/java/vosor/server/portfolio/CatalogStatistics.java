package vosor.server.portfolio;

/** Số liệu Proposal/Package cho trang Thống kê (UC40). */
public interface CatalogStatistics {

	/** Số Proposal, Package đang Open tại thời điểm gọi. */
	OpenCounts countOpen();

	record OpenCounts(long proposals, long packages) {
	}

}
