package vosor.server.negotiate;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

import vosor.server.account.Organization;

/** Tra cứu Negotiate cho các module khác. */
public interface NegotiateDirectory {

	/** @return Negotiate theo id; id không tồn tại thì không có trong kết quả */
	Map<Long, NegotiateInfo> find(Collection<Long> negotiateIds);

	/** Id các Negotiate đã ký ({@code SIGNED} hoặc {@code COMPLETE}) mà tổ chức là một bên. */
	Set<Long> findSignedIds(Organization party);

	/** Id các Negotiate đang {@code SIGNED} đã nhận đủ checklist, tức là phải có Post-report (BR25). */
	List<Long> findIdsWithCompletedChecklist();

}
