-- Kiểu enum dùng chung, theo VOSOR_ERD (DBML)

create type account_type as enum ('SPONSOR', 'ORGANIZER');
create type account_status as enum ('ACTIVE', 'BLOCKED');
create type verification_status as enum ('PENDING', 'APPROVED', 'REJECTED');
create type sanction_type as enum ('WARNING', 'BLOCK', 'UNBLOCK');
create type org_warning_type as enum ('TERMINATION_PRECEDENT', 'LATE_BENEFIT');
create type program_scale_level as enum ('SCHOOL', 'REGIONAL', 'NATIONAL', 'INTERNATIONAL');
create type package_type as enum ('CASH', 'IN_KIND');
create type proposal_source as enum ('BUILDER', 'UPLOAD');
create type file_format as enum ('PDF', 'DOCX');
create type request_status as enum ('PENDING', 'ACCEPTED', 'REJECTED');
create type bidding_subject_type as enum ('PROGRAM', 'PACKAGE');
create type participation_mode as enum ('PUBLIC', 'VERIFIED_ONLY', 'INVITE_ONLY');
create type bidding_status as enum ('UPCOMING', 'LIVE', 'ENDED');
create type deal_source as enum ('APPLICATION', 'INTEREST', 'BIDDING');
create type deal_status as enum ('NEGOTIATING', 'SIGNED', 'PAID', 'DELIVERING_BENEFIT', 'COMPLETED', 'CANCELLED', 'TERMINATED');
create type deal_completion_method as enum ('SPONSOR_CONFIRMED', 'AUTO_OVERDUE');
create type completion_response as enum ('PENDING', 'CONFIRMED', 'INSUFFICIENT');
create type report_target_type as enum ('PROGRAM', 'PACKAGE', 'ORGANIZATION');
create type report_status as enum ('PENDING', 'RESOLVED', 'DISMISSED');
create type report_action as enum ('HIDE_POST', 'WARN', 'BLOCK', 'NONE');
create type notification_type as enum (
    'NEW_APPLICATION', 'APPLICATION_RESULT', 'NEW_INTEREST', 'INTEREST_RESULT', 'NEW_MESSAGE',
    'BIDDING_INVITATION', 'BIDDING_STARTED', 'BIDDING_RESULT', 'DEAL_UPDATE',
    'VERIFICATION_RESULT', 'REPORT_RESULT', 'SANCTION'
);
