package cl.telemodem.jdbcservice2.domain.statements;

import cl.telemodem.jdbcservice2.domain.core.DroolsGlobal;
import cl.telemodem.jdbcservice2.domain.core.SqlStatementHandler;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.model.StatementDTO;

@DroolsGlobal
public class DropUserStatement extends SqlStatementHandler {

	@Override
	protected ProviderStatementDTO parse(StatementDTO query) throws Exception {
		ProviderStatementDTO dto = new ProviderStatementDTO();
		String dropuserStatement = query.getQuery();
		String[] tokens = dropuserStatement.split("\\s+");
		String username = tokens[2].trim().toUpperCase();
		if (tokens.length != 3 || !"DROP".equalsIgnoreCase(tokens[0]) || !"USER".equalsIgnoreCase(tokens[1])) {
			  throw new IllegalArgumentException("Invalid DROP USER command");
		}
		if (!engine.getAllSchemas().containsKey(username)) {
			  throw new IllegalArgumentException("USER NOT EXISTS");
		}
		dto.setSchema(query.getOwner());
		dto.setUsername(username);
		return dto;
	}

	@Override
	protected void run(StatementDTO query, ProviderStatementDTO statementDTO,QueryContextDTO context) throws Exception {
		session.dropUser(statementDTO.getUsername(),query.getOffset());
	}

	@Override
	public Boolean isAbleTo(QueryContextDTO query) throws Exception {
		return (pservice.isAbleTo("MAKE", "BASE" , query.getOwner().toUpperCase().trim()));
	}

}
