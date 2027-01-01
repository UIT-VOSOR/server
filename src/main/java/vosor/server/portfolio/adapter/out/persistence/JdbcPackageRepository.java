package vosor.server.portfolio.adapter.out.persistence;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Component;

import vosor.server.common.Cursor;
import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;
import vosor.server.portfolio.OpenStatus;
import vosor.server.portfolio.PackageInfo.Item;
import vosor.server.portfolio.application.CustomField;
import vosor.server.portfolio.application.PackageContent;
import vosor.server.portfolio.application.port.PackageRepository;

@Component
class JdbcPackageRepository implements PackageRepository {

	private final JdbcClient jdbc;

	JdbcPackageRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Optional<PackageData> find(long packageId) {
		return read(List.of(packageId)).stream().findFirst();
	}

	@Override
	public CursorPage<PackageData> findByOwner(long sponsorPortfolioId, CursorPageRequest page) {
		StatementSpec query = jdbc
				.sql("select p.id from packages p where p.sponsor_portfolio_id = :owner" + CatalogRows.PAGE)
				.param("owner", sponsorPortfolioId);
		return CursorPage.of(read(CatalogRows.page(query, page).query(Long.class).list()), page,
				row -> new Cursor(row.createdAt(), row.info().id()));
	}

	/** Khóa bằng câu lệnh riêng: câu lệnh phải chờ khóa vẫn đọc bảng con theo ảnh chụp cũ. */
	@Override
	public Optional<PackageData> lock(long packageId) {
		jdbc.sql("select id from packages where id = ? for update").param(packageId).query(Long.class).optional();
		return find(packageId);
	}

	@Override
	public long create(long sponsorPortfolioId, PackageContent content) {
		long id = bind(jdbc.sql("""
				insert into packages (sponsor_portfolio_id, name, description, type, cash_amount, expected_benefits)
				values (:owner, :name, :description, cast(:type as package_type), cast(:cashAmount as numeric),
				        :expectedBenefits)
				returning id
				""").param("owner", sponsorPortfolioId), content).query(Long.class).single();
		saveItems(id, content.items());
		CatalogRows.replaceFields(jdbc, "package", id, content.fieldIds(), content.customFields());
		return id;
	}

	@Override
	public void update(long packageId, PackageContent content) {
		bind(jdbc.sql("""
				update packages set name = :name, description = :description, type = cast(:type as package_type),
				       cash_amount = cast(:cashAmount as numeric), expected_benefits = :expectedBenefits,
				       updated_at = now()
				where id = :id
				""").param("id", packageId), content).update();
		jdbc.sql("delete from package_items where package_id = ? and id <> all(cast(? as bigint[]))")
				.params(packageId, CatalogRows.array(content.keptItemIds())).update();
		saveItems(packageId, content.items());
		CatalogRows.replaceFields(jdbc, "package", packageId, content.fieldIds(), content.customFields());
	}

	@Override
	public void updateStatus(long packageId, OpenStatus status) {
		jdbc.sql("update packages set status = cast(? as open_status), updated_at = now() where id = ?")
				.params(status.name(), packageId).update();
	}

	/** Khóa ngoại của các bảng đính kèm không cascade nên CSDL từ chối nếu đã từng đính kèm (BR31). */
	@Override
	public boolean delete(long packageId) {
		try {
			jdbc.sql("delete from packages where id = ?").param(packageId).update();
			return true;
		}
		catch (DataIntegrityViolationException ex) {
			return false;
		}
	}

	/** Hiện vật có id thì sửa tại chỗ, không có thì thêm mới; thứ tự theo danh sách. */
	private void saveItems(long packageId, List<PackageContent.Item> items) {
		for (int i = 0; i < items.size(); i++) {
			PackageContent.Item item = items.get(i);
			StatementSpec statement = item.id() == null ? jdbc.sql("""
					insert into package_items (package_id, name, quantity, unit, estimated_value, sort_order)
					values (:packageId, :name, :quantity, :unit, cast(:estimatedValue as numeric), :sortOrder)
					""") : jdbc.sql("""
					update package_items set name = :name, quantity = :quantity, unit = :unit,
					       estimated_value = cast(:estimatedValue as numeric), sort_order = :sortOrder
					where id = :id and package_id = :packageId
					""").param("id", item.id());
			statement.param("packageId", packageId).param("name", item.name()).param("quantity", item.quantity())
					.param("unit", item.unit()).param("estimatedValue", item.estimatedValue()).param("sortOrder", i)
					.update();
		}
	}

	private static StatementSpec bind(StatementSpec statement, PackageContent content) {
		return statement.param("name", content.name()).param("description", content.description())
				.param("type", content.type().name()).param("cashAmount", content.cashAmount())
				.param("expectedBenefits", content.expectedBenefits());
	}

	/** Mới nhất trước. */
	private List<PackageData> read(List<Long> ids) {
		Map<Long, List<Item>> items = CatalogRows.items(jdbc, ids);
		Map<Long, List<CustomField>> customFields = CatalogRows.customFields(jdbc, "package_custom_fields",
				"package_id", ids);
		return jdbc.sql(CatalogRows.SELECT_PACKAGES
				+ "p.id = any(cast(:ids as bigint[])) order by p.created_at desc, p.id desc")
				.param("ids", CatalogRows.array(ids))
				.query((rs, rowNum) -> new PackageData(CatalogRows.packageInfo(rs, items),
						customFields.getOrDefault(rs.getLong("id"), List.of()),
						CatalogRows.instant(rs, "created_at"), CatalogRows.instant(rs, "updated_at")))
				.list();
	}

}
