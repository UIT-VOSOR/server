package vosor.server.postreport.adapter.in.event;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import vosor.server.negotiate.ChecklistCompletedEvent;
import vosor.server.postreport.application.PostReportOpeningService;

@Component
class ChecklistCompletedListener {

	private final PostReportOpeningService opening;

	ChecklistCompletedListener(PostReportOpeningService opening) {
		this.opening = opening;
	}

	@ApplicationModuleListener
	void on(ChecklistCompletedEvent event) {
		opening.open(event.negotiateId());
	}

}
