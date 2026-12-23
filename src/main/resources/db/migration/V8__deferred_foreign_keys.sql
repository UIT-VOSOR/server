-- Khóa ngoại trỏ tới bảng được tạo ở migration sau bảng chứa cột (index đã tạo cùng bảng).

alter table warnings
    add constraint warnings_violation_report_id_fkey
        foreign key (violation_report_id) references violation_reports (id),
    add constraint warnings_post_id_fkey
        foreign key (post_id) references posts (id),
    add constraint warnings_present_session_id_fkey
        foreign key (present_session_id) references present_sessions (id);

alter table account_blocks
    add constraint account_blocks_violation_report_id_fkey
        foreign key (violation_report_id) references violation_reports (id),
    add constraint account_blocks_present_session_id_fkey
        foreign key (present_session_id) references present_sessions (id);

alter table connection_requests
    add constraint connection_requests_negotiate_id_fkey
        foreign key (negotiate_id) references negotiates (id);
