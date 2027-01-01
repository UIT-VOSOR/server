package vosor.server.common.config;

import java.util.Arrays;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Dừng khởi động khi cấu hình {@code vosor.*} trỏ tới biến môi trường chưa đặt.
 *
 * <p>{@code @ConfigurationProperties} không báo lỗi trong trường hợp này mà giữ nguyên chuỗi {@code ${TEN_BIEN}}, nên một
 * khóa bí mật bị quên sẽ có giá trị ai đọc mã nguồn cũng biết.
 */
@Component
class RequiredSettingsCheck implements BeanFactoryPostProcessor, EnvironmentAware {

	private static final String PREFIX = "vosor.";

	private ConfigurableEnvironment environment;

	@Override
	public void setEnvironment(Environment environment) {
		this.environment = (ConfigurableEnvironment) environment;
	}

	@Override
	public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
		environment.getPropertySources().stream()
				.filter(EnumerablePropertySource.class::isInstance)
				.flatMap(source -> Arrays.stream(((EnumerablePropertySource<?>) source).getPropertyNames()))
				.filter(name -> name.startsWith(PREFIX))
				.distinct()
				// Đọc giá trị là đủ: Environment ném lỗi nêu tên biến nếu không phân giải được
				.forEach(environment::getProperty);
	}

}
