package vosor.server.account;

import java.util.Set;

/** Danh mục lĩnh vực (BR04) cho các module khác. */
public interface FieldCatalog {

	/** Mọi id đều có trong danh mục. */
	boolean allExist(Set<Long> fieldIds);

}
