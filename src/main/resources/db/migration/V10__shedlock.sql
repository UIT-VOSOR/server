-- Khóa phân tán cho tác vụ định kỳ (ShedLock): khi chạy nhiều instance, mỗi lần chạy của một job
-- chỉ thực hiện trên một instance. Thời gian khóa so theo giờ của CSDL (usingDbTime).

create table shedlock (
    name       varchar(64)  not null primary key,
    lock_until timestamptz  not null,
    locked_at  timestamptz  not null,
    locked_by  varchar(255) not null
);
