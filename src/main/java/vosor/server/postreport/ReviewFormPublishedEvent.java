package vosor.server.postreport;

/** Một bên vừa công bố form đánh giá, đối tác xem và điền được từ lúc này (quyết định D-26). */
public record ReviewFormPublishedEvent(long reviewFormId, long negotiateId, long proposalId, long partnerAccountId) {
}
