package vosor.server.account.application;

import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.account.FieldCatalog;
import vosor.server.account.application.port.FieldRepository;

@Service
@Transactional(readOnly = true)
class FieldCatalogService implements FieldCatalog {

	private final FieldRepository fields;

	FieldCatalogService(FieldRepository fields) {
		this.fields = fields;
	}

	@Override
	public boolean allExist(Set<Long> fieldIds) {
		return fields.allExist(fieldIds);
	}

}
