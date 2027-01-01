package vosor.server.portfolio.adapter.in.web;

import org.jspecify.annotations.Nullable;

import vosor.server.portfolio.application.CustomField;

record CustomFieldResponse(String label, @Nullable String value) {

	static CustomFieldResponse of(CustomField field) {
		return new CustomFieldResponse(field.label(), field.value());
	}

}
