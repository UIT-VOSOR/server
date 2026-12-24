package vosor.server.account.adapter.in.web;

import org.jspecify.annotations.Nullable;

import vosor.server.account.application.port.PortfolioRepository.FieldItem;

record FieldResponse(long id, String name, @Nullable String description) {

	static FieldResponse of(FieldItem field) {
		return new FieldResponse(field.id(), field.name(), field.description());
	}

}
