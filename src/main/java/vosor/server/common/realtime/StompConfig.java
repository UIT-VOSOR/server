package vosor.server.common.realtime;

import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;
import org.springframework.web.socket.server.HandshakeInterceptor;

import vosor.server.common.web.ClientIpResolver;
import vosor.server.common.web.CorsProperties;

/** STOMP trên WebSocket tại {@code /ws}, simple broker trong tiến trình (AD-02, AD-07). */
@Configuration(proxyBeanMethods = false)
@EnableWebSocketMessageBroker
@EnableConfigurationProperties(RealtimeProperties.class)
class StompConfig implements WebSocketMessageBrokerConfigurer {

	/** Ngắn hơn nhiều so với thời gian Cloudflare giữ một WebSocket không có dữ liệu (100 giây). */
	private static final long[] HEARTBEAT_MILLIS = { 20_000, 20_000 };

	/** Client chỉ gửi CONNECT, SUBSCRIBE nên frame luôn nhỏ. */
	private static final int MAX_FRAME_BYTES = 8 * 1024;

	private final StompAccessInterceptor accessInterceptor;

	private final StompErrorHandler errorHandler;

	private final ConnectionRegistry connections;

	private final ClientIpResolver clientIps;

	private final CorsProperties cors;

	private final TaskScheduler heartbeatScheduler;

	StompConfig(StompAccessInterceptor accessInterceptor, StompErrorHandler errorHandler,
			ConnectionRegistry connections, ClientIpResolver clientIps, CorsProperties cors,
			@Lazy @Qualifier("messageBrokerTaskScheduler") TaskScheduler heartbeatScheduler) {
		this.accessInterceptor = accessInterceptor;
		this.errorHandler = errorHandler;
		this.connections = connections;
		this.clientIps = clientIps;
		this.cors = cors;
		this.heartbeatScheduler = heartbeatScheduler;
	}

	@Override
	public void registerStompEndpoints(StompEndpointRegistry registry) {
		registry.addEndpoint("/ws")
				// Mobile không gửi Origin nên không bị ảnh hưởng
				.setAllowedOrigins(cors.allowedOrigins().toArray(String[]::new))
				.addInterceptors(new ClientIpInterceptor());
		registry.setErrorHandler(errorHandler);
	}

	@Override
	public void configureMessageBroker(MessageBrokerRegistry registry) {
		registry.enableSimpleBroker("/topic/", "/queue/").setHeartbeatValue(HEARTBEAT_MILLIS)
				.setTaskScheduler(heartbeatScheduler);
		// Tin nhắn, bình luận tới client đúng thứ tự publish
		registry.setPreservePublishOrder(true);
	}

	@Override
	public void configureClientInboundChannel(ChannelRegistration registration) {
		registration.interceptors(accessInterceptor);
	}

	@Override
	public void configureWebSocketTransport(WebSocketTransportRegistration registration) {
		registration.setMessageSizeLimit(MAX_FRAME_BYTES);
		registration.addDecoratorFactory(handler -> new ConnectionTrackingHandler(handler, connections));
	}

	private final class ClientIpInterceptor implements HandshakeInterceptor {

		@Override
		public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
				WebSocketHandler handler, Map<String, Object> attributes) {
			attributes.put(ConnectionTrackingHandler.CLIENT_IP,
					clientIps.resolve(((ServletServerHttpRequest) request).getServletRequest()));
			return true;
		}

		@Override
		public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler handler,
				Exception exception) {
		}

	}

}
