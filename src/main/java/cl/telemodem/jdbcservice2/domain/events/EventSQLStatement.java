package cl.telemodem.jdbcservice2.domain.events;

import org.springframework.context.ApplicationEvent;
import lombok.Getter;
import lombok.Setter;

public class EventSQLStatement extends ApplicationEvent  {

	private static final long serialVersionUID = 1L;
	@Getter
	@Setter
	private String sql;
	@Getter
	@Setter
	private String owner;
	
	public EventSQLStatement(Object source,String sql,String owner) {
		super(source);
		this.sql = sql;
		this.owner = owner;
	}

}
