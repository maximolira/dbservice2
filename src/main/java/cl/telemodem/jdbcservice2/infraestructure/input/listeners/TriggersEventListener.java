package cl.telemodem.jdbcservice2.infraestructure.input.listeners;


import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationListener;
import org.springframework.stereotype.Component;

import cl.telemodem.jdbcservice2.domain.events.EventSQLStatement;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import lombok.extern.log4j.Log4j2;

@Log4j2
@Component
public class TriggersEventListener implements ApplicationListener<EventSQLStatement> {

	@Autowired
	EngineService engine;
	
	@Override
	public void onApplicationEvent(EventSQLStatement event) {
		log.debug("SQL TRIGGER {}, OWNER {}", event.getSql(),event.getOwner());		
		this.engine.executeStatements(event.getSql(), event.getOwner(),true,false);
	}

}
