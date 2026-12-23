-- Kiểu enum dùng chung, theo VOSOR_ERD (DBML) bản 23/12/2026

-- Tài khoản
create type account_type as enum ('VOLUNTEER', 'SPONSOR');
create type account_status as enum ('NORMAL', 'WARNED', 'BLOCKED');
create type auth_token_purpose as enum ('EMAIL_VERIFICATION', 'PASSWORD_RESET');
create type warning_reason as enum ('MANUAL', 'VIOLATION_REPORT', 'POST_DELETED', 'PRESENT_VIOLATION',
    'VERIFICATION_REVOKED');
create type verification_status as enum ('PENDING', 'ACCEPTED', 'DENIED');

-- Proposal, Package
create type scale_level as enum ('SCHOOL', 'REGIONAL', 'NATIONAL', 'INTERNATIONAL');
create type package_type as enum ('CASH', 'IN_KIND');
create type open_status as enum ('OPEN', 'CLOSED');

-- Post, Present, yêu cầu Apply/Interest
create type visibility as enum ('PUBLIC', 'VERIFIED_ONLY', 'ONLY_ME');
create type present_status as enum ('PENDING', 'LIVE', 'ENDED');
create type present_end_reason as enum ('OWNER_ENDED', 'CONNECTION_LOST', 'ADMIN_STOPPED');
create type request_direction as enum ('APPLY', 'INTEREST');
create type request_source_type as enum ('POST', 'PRESENT_SESSION');

-- Chat, Negotiate, thanh toán
create type conversation_type as enum ('STANDARD', 'NEGOTIATE');
create type negotiate_status as enum ('PENDING', 'SIGNED', 'CANCEL', 'COMPLETE');
create type cancel_source as enum ('BOTH_PARTIES', 'ADMIN', 'ACCOUNT_BLOCKED');
create type complete_source as enum ('BOTH_SUBMITTED', 'ADMIN_FORCED', 'ACCOUNT_BLOCKED');
create type checklist_item_type as enum ('CASH', 'IN_KIND');
create type payment_order_status as enum ('PENDING', 'PAID', 'EXPIRED', 'FAILED');

-- Post-report
create type question_type as enum ('STAR', 'TEXT');

-- Quản trị, thông báo
create type report_target_type as enum ('PORTFOLIO', 'POST', 'PRESENT_SESSION', 'POST_REPORT_ANSWER',
    'POST_REPORT_EVIDENCE', 'MISSING_FORM', 'POST_REPORT_OVERDUE', 'NEGOTIATE_DEADLOCK');
create type report_status as enum ('PENDING', 'RESOLVED', 'DISMISSED');
create type report_action_type as enum ('WARN', 'BLOCK', 'DELETE_POST', 'STOP_PRESENT_SESSION',
    'DELETE_PRESENT_SESSION', 'DELETE_POST_REPORT_PART', 'FORCE_COMPLETE', 'CANCEL_NEGOTIATE');
create type notification_type as enum ('NEW_REQUEST', 'NEGOTIATE_MATCHED', 'PARTNER_DECISION', 'NEGOTIATE_UPDATE',
    'NEW_MESSAGE', 'NEW_COMMENT', 'COMMENT_REPORTED', 'PRESENT_ENDED', 'PRESENT_CANCELLED', 'POST_REPORT_OPENED',
    'POST_REPORT_RESUBMIT', 'VERIFICATION_RESULT', 'VERIFICATION_REVOKED', 'WARNING', 'BLOCK', 'REPORT_RESULT');
