package vosor.server.negotiate.application;

import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import vosor.server.negotiate.ChecklistCompletedEvent;
import vosor.server.negotiate.application.port.ChecklistRepository;
import vosor.server.negotiate.domain.Negotiate;

/**
 * Đánh dấu mục checklist đã nhận, chung cho hiện vật (UC41) và khoản hiện kim (UC30). Gọi trong giao dịch đã khóa
 * Negotiate, để hai mục cuối được nhận cùng lúc vẫn phát đúng một sự kiện.
 */
@Component
class ChecklistReceipts {

	private final ChecklistRepository checklists;

	private final ApplicationEventPublisher events;

	ChecklistReceipts(ChecklistRepository checklists, ApplicationEventPublisher events) {
		this.checklists = checklists;
		this.events = events;
	}

	/**
	 * Nhận mục cuối cùng thì phát {@link ChecklistCompletedEvent} (BR25).
	 *
	 * @return {@code false} nếu mục không còn chờ nhận
	 */
	boolean receive(Negotiate negotiate, long itemId) {
		List<ChecklistItem> waiting = checklists.findByNegotiates(List.of(negotiate.id())).stream()
				.filter(item -> !item.received()).toList();
		if (waiting.stream().noneMatch(item -> item.id() == itemId)) {
			return false;
		}
		checklists.updateReceived(itemId, true);
		if (waiting.size() == 1) {
			events.publishEvent(new ChecklistCompletedEvent(negotiate.id(), negotiate.proposalId()));
		}
		return true;
	}

}
