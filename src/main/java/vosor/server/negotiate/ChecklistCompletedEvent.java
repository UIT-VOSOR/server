package vosor.server.negotiate;

/** Mọi mục checklist của Negotiate đã nhận đủ: checklist bị khóa, Post-report được mở (BR25). */
public record ChecklistCompletedEvent(long negotiateId, long proposalId) {
}
