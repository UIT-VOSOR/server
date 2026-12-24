package vosor.server.account.adapter.out.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.jspecify.annotations.Nullable;

/** Bảng {@code fields}; mới ánh xạ các cột cần cho việc chọn lĩnh vực. */
@Entity
@Table(name = "fields")
class FieldEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String name;

	private @Nullable String description;

	protected FieldEntity() {
	}

	Long getId() {
		return id;
	}

	String getName() {
		return name;
	}

	@Nullable String getDescription() {
		return description;
	}

}
