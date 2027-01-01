package vosor.server.account;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.event.RecordApplicationEvents;

import vosor.server.TestcontainersConfiguration;
import vosor.server.common.mail.FakeMailConfiguration;
import vosor.server.common.storage.FakeStorageConfiguration;

/** Cấu hình chung cho test API của các module, để các lớp dùng lại một ngữ cảnh Spring và một CSDL. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = { "vosor.auth.registration-cleanup-cron=-", "vosor.auth.warning-expiry-cron=-",
		"vosor.payment.reconcile-cron=-", "vosor.post-report.open-missing-cron=-" })
@Import({ TestcontainersConfiguration.class, FakeMailConfiguration.class, FakeStorageConfiguration.class })
@RecordApplicationEvents
public @interface AccountApiTest {
}
