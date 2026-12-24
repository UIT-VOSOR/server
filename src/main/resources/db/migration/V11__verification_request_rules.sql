-- Module account: quy tắc của yêu cầu xác minh (UC05, UC39)

-- Mỗi tổ chức có tối đa một yêu cầu chờ duyệt
create unique index verification_requests_one_pending_uk on verification_requests (account_id)
    where status = 'PENDING';

alter table verification_requests
    -- Từ chối bắt buộc kèm lý do
    add constraint verification_requests_deny_reason_chk check ((status = 'DENIED') = (deny_reason is not null)),
    -- Đã duyệt thì phải có người duyệt và thời điểm duyệt
    add constraint verification_requests_review_chk check (
        (status = 'PENDING') = (reviewed_by is null) and (status = 'PENDING') = (reviewed_at is null));
