package vosor.server.marketplace.adapter.in.event;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import vosor.server.marketplace.application.PostSearchIndexer;
import vosor.server.portfolio.PackageUpdatedEvent;
import vosor.server.portfolio.ProposalUpdatedEvent;

/** Cập nhật dữ liệu tìm kiếm của các bài đăng khi Proposal/Package đính kèm thay đổi. */
@Component
class PostSearchListener {

	private final PostSearchIndexer indexer;

	PostSearchListener(PostSearchIndexer indexer) {
		this.indexer = indexer;
	}

	@ApplicationModuleListener
	void on(ProposalUpdatedEvent event) {
		indexer.refreshByProposal(event.proposalId());
	}

	@ApplicationModuleListener
	void on(PackageUpdatedEvent event) {
		indexer.refreshByPackage(event.packageId());
	}

}
