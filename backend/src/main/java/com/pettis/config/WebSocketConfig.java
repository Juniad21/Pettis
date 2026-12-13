package com.pettis.config;

import java.util.LinkedHashSet;
import java.util.Set;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * Real-time messenger over STOMP (plain WebSocket, no SockJS) at /ws with the in-memory simple broker.
 * <ul>
 *   <li>Allowed origins: FRONTEND_URL (also the Cloudflare tunnel address when it is set there) plus
 *       localhost:3000 and 127.0.0.1:3000, the same list as the REST CORS settings.</li>
 *   <li>Broker destinations: /topic/community.{id}, /topic/presence, /user/queue/messages,
 *       /user/queue/notifications. Application destinations start with /app (typing, viewing, heartbeat).</li>
 *   <li>STOMP heartbeats every 20 seconds keep idle connections open through proxies and tunnels.</li>
 * </ul>
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final AppProperties props;
    private final StompAuthInterceptor auth;

    public WebSocketConfig(AppProperties props, StompAuthInterceptor auth) {
        this.props = props;
        this.auth = auth;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws").setAllowedOriginPatterns(allowedOrigins(props.frontendUrl()));
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        // A private scheduler (not a bean), so the app's @Scheduled jobs are not affected
        ThreadPoolTaskScheduler heartbeat = new ThreadPoolTaskScheduler();
        heartbeat.setPoolSize(1);
        heartbeat.setThreadNamePrefix("ws-heartbeat-");
        heartbeat.initialize();
        registry.enableSimpleBroker("/topic", "/queue")
                .setHeartbeatValue(new long[] {20_000, 20_000})
                .setTaskScheduler(heartbeat);
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(auth);
    }

    static String[] allowedOrigins(String frontendUrl) {
        Set<String> origins = new LinkedHashSet<>();
        if (frontendUrl != null && !frontendUrl.isBlank()) {
            origins.add(frontendUrl.trim().replaceAll("/+$", ""));
        }
        origins.add("http://localhost:3000");
        origins.add("http://127.0.0.1:3000");
        return origins.toArray(String[]::new);
    }
}
