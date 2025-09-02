package cl.telemodem.jdbcservice2.infraestructure.confs;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.standard.ServletServerContainerFactoryBean;

import cl.telemodem.jdbcservice2.infraestructure.input.websocket.JdbcWebSocketHandler;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final JdbcWebSocketHandler jdbcWebSocketHandler;

    public WebSocketConfig(JdbcWebSocketHandler jdbcWebSocketHandler) {
        this.jdbcWebSocketHandler = jdbcWebSocketHandler;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(jdbcWebSocketHandler, "/ws/jdbc")
                .setAllowedOrigins("*");
    }
    
    
}
