-- Module administration: quy tắc gửi báo cáo vi phạm (UC43, quyết định D-10)

-- Mỗi tổ chức có tối đa một báo cáo chờ xử lý cho mỗi portfolio, mỗi bài đăng
create unique index violation_reports_one_pending_account_uk
    on violation_reports (reporter_account_id, target_account_id)
    where status = 'PENDING' and target_account_id is not null;
create unique index violation_reports_one_pending_post_uk
    on violation_reports (reporter_account_id, target_post_id)
    where status = 'PENDING' and target_post_id is not null;

-- Mỗi tổ chức có tối đa một lần chặn đang mở (UC37)
create unique index account_blocks_one_open_uk on account_blocks (account_id) where unblocked_at is null;
