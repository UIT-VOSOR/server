-- Dữ liệu mẫu cho dev/test: danh mục lĩnh vực ban đầu. Chỉ nạp ở profile dev (application-dev.yaml);
-- trên prod, Quản trị viên tự tạo lĩnh vực (UC64).
-- Migration lặp lại (R__): chạy lại khi nội dung file đổi; on conflict giữ nguyên lĩnh vực đã có.

insert into fields (name)
values ('Tình nguyện'),
       ('Học thuật'),
       ('Nghệ thuật'),
       ('Thể thao')
on conflict (name) do nothing;
