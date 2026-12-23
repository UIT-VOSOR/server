package vosor.server;

import java.util.TimeZone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.modulith.Modulithic;

@SpringBootApplication
@Modulithic(systemName = "VOSOR", sharedModules = "common")
public class ServerApplication {

	public static void main(String[] args) {
		// Chạy JVM theo UTC: driver PostgreSQL gửi múi giờ JVM khi kết nối, và giá trị mặc định
		// trên Windows ("Asia/Saigon") bị PostgreSQL từ chối.
		TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
		SpringApplication.run(ServerApplication.class, args);
	}

}
