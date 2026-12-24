-- Module marketplace: tìm kiếm và lọc bài đăng (UC08, #34)

create extension if not exists unaccent;
create extension if not exists pg_trgm;

-- Bảng đọc, ghi cùng giao dịch với bài đăng và cập nhật khi Proposal/Package đính kèm thay đổi.
-- Quyền xem, xóa mềm, thời điểm đăng đọc từ posts.
create table post_search (
    post_id           bigint         primary key references posts (id) on delete cascade,
    -- Caption, tên và mô tả Proposal/Package; đã chuyển chữ thường, bỏ dấu
    search_text       text           not null,
    search_vector     tsvector       not null generated always as (to_tsvector('simple'::regconfig, search_text)) stored,
    field_ids         bigint[]       not null,
    -- Bài của Volunteer
    participant_count integer,
    scale_level       scale_level,
    required_budget   numeric(15, 0),
    -- Bài của Sponsor
    package_types     package_type[],
    cash_amounts      numeric[],
    updated_at        timestamptz    not null default now()
);
create index post_search_search_vector_idx on post_search using gin (search_vector);
create index post_search_search_text_idx on post_search using gin (search_text gin_trgm_ops);
create index post_search_field_ids_idx on post_search using gin (field_ids);

-- Danh sách Marketplace: mới nhất trước, phân trang theo con trỏ (created_at, id)
create index posts_feed_idx on posts (created_at desc, id desc) where deleted_at is null;
