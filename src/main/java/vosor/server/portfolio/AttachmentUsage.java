package vosor.server.portfolio;

/**
 * Cho biết Proposal/Package có đang gắn với hoạt động chưa kết thúc không; đang gắn thì không được chuyển sang Closed
 * (BR22). Module sở hữu hoạt động đó cài đặt interface này trên bảng của mình, vì portfolio không được gọi ngược các
 * module dùng nó.
 */
public interface AttachmentUsage {

	boolean isProposalInUse(long proposalId);

	boolean isPackageInUse(long packageId);

}
