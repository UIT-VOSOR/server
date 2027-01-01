-- Module administration: thông báo (UC36, quyết định D-16)

-- Khóa của sự kiện đã sinh ra thông báo. Sự kiện có thể được phát lại, mỗi tổ chức chỉ nhận một thông báo cho một sự kiện
alter table notifications add column event_key varchar(100) not null;
create unique index notifications_account_event_uk on notifications (account_id, event_key);

-- Đếm thông báo chưa đọc
create index notifications_unread_account_id_idx on notifications (account_id) where not is_read;
