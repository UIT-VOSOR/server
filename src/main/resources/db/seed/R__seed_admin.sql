-- Quản trị viên mặc định cho dev/test: admin@system.com / bchcnpm. Chỉ nạp ở profile dev (application-dev.yaml).
-- KHÔNG đưa vào db/migration: mật khẩu nằm trong repo nên không được dùng cho prod.
-- Migration lặp lại (R__): chỉ chạy lại khi nội dung file đổi; on conflict giữ nguyên tài khoản đã có.

insert into admins (email, password_hash, full_name)
values ('admin@system.com', '$2a$10$ZjtfIT7Tt6VBBFKJ/jsyue5rAyv3WjHcmqiWQF7vUVQO9bGQQrZoK', 'admin')
on conflict (email) do nothing;
