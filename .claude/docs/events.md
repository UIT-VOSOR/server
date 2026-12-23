# Sự kiện giữa module

Spring Modulith event publication registry (JPA, bảng `event_publication`) làm outbox: sự kiện ghi cùng giao dịch nghiệp vụ, publication chưa hoàn tất được phát lại khi khởi động lại.

- **Đặt tên**: `record` ở package gốc của module phát (là API công khai), tên `<Đối tượng><Động từ quá khứ>Event`, ví dụ `NegotiateSignedEvent`, `PresentSessionEndedEvent`. Kiểm tra trong `ModularityTests`.
- **Nội dung**: chỉ id và giá trị bất biến (`Long`, `String`, enum công khai, `Instant`, `BigDecimal`), không chứa entity. Listener cần thêm dữ liệu thì gọi API công khai của module phát.
- **Phát**: `ApplicationEventPublisher.publishEvent(...)` bên trong `@Transactional` của use case (lớp `application`).
- **Nghe**: `@ApplicationModuleListener` (bất đồng bộ, giao dịch riêng, sau commit), đặt ở `adapter.in` của module nghe. Listener phải **idempotent** vì sự kiện có thể được phát lại.
- **Versioning**: registry lưu tên lớp đầy đủ và JSON của sự kiện, nên chỉ thay đổi tương thích ngược: thêm trường mới (listener chấp nhận `null`). Không đổi tên/di chuyển lớp, không đổi tên/xóa/đổi kiểu trường. Thay đổi phá vỡ: tạo lớp mới hậu tố `V2` (ví dụ `NegotiateSignedEventV2`), chuyển bên phát sang lớp mới, giữ lớp và listener cũ đến khi không còn publication chưa hoàn tất của kiểu cũ rồi mới xóa.

## Cấu hình

`application.yaml`, nhóm `spring.modulith.events`:

- `republish-outstanding-events-on-restart: true`: phát lại publication chưa hoàn tất khi khởi động.
- `completion-mode: update`: publication hoàn tất được giữ lại kèm `completion_date`.

## Kiểm thử

- `ModularityTests.eventsAreRecordsInModuleRootPackage`: kiểm tra quy ước đặt tên.
- `common/events/EventPublicationTests`: dùng Scenario API để kiểm tra publication được ghi, hoàn tất, phát lại sau lỗi và không ghi khi giao dịch rollback.
- `common/events/EventRepublishOnRestartTests`: khởi động lại ứng dụng thật để kiểm tra việc phát lại.
