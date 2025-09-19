package cl.telemodem.jdbcservice2.infraestructure.input.controllers;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.handler.annotation.SendTo;
import org.springframework.stereotype.Controller;

import cl.telemodem.jdbcservice2.application.input.EnginePort;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.infraestructure.serializers.KryoSerializer;
import lombok.extern.log4j.Log4j2;

@Log4j2
@Controller
public class WALStompController {

	private KryoSerializer kryoSerializer = new KryoSerializer();
	
	@Autowired
    private EnginePort engine;
	
	
	
    @MessageMapping("/wal")
    @SendTo("/topic/wal")
    public byte[] receiveWal(@Payload byte[] payload, @Header(name = "clusterID", required = false) String clusterID) {
        log.info("msg received");
    	try {
        	if(!engine.getClusterID().equals(clusterID)) {
        		QueryContextDTO dto = kryoSerializer.deserialize(payload, QueryContextDTO.class);
            	engine.handleWalCommit(dto);
                log.info("Follower recibió y aplicó commit con id: {} " , dto.getQueryId());	
        	}
        	return payload;
        } catch (Exception e) {
            throw new RuntimeException("hubo un problema en el controlador STOMP");
        }
    }
}
