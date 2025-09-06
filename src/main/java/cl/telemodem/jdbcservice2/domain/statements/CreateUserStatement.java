package cl.telemodem.jdbcservice2.domain.statements;

import cl.telemodem.jdbcservice2.domain.core.DroolsGlobal;
import cl.telemodem.jdbcservice2.domain.core.SqlStatementHandler;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.model.StatementDTO;

@DroolsGlobal
public class CreateUserStatement extends SqlStatementHandler  {

	@Override
	protected ProviderStatementDTO parse(StatementDTO query) throws Exception {
		ProviderStatementDTO dto = new ProviderStatementDTO();
		String createUser = query.getQuery();
		String[] tokens = createUser.split("\\s+");
		if (tokens.length < 6 || !"CREATE".equalsIgnoreCase(tokens[0]) || !"USER".equalsIgnoreCase(tokens[1])) {
		        throw new IllegalArgumentException("Invalid CREATE USER command");
		}
		String username = tokens[2]; // TESTUSER
		String pwd = createUser.substring(createUser.indexOf("IDENTIFIED BY") + 13).trim().replaceAll("'", "");
		
		if(engine.getAllSchemas().containsKey(username.toUpperCase())) {
			throw new IllegalArgumentException("USER ALREADY EXISTS");
		}
		dto.setUsername(username);
		dto.setPwd(pwd);
		dto.setSchema(query.getOwner());
		return dto;
	}

	@Override
	protected void run(StatementDTO query, ProviderStatementDTO statementDTO,QueryContextDTO context) throws Exception {
		session.createUser(statementDTO.getUsername(), statementDTO.getPwd(), statementDTO.getSchema(),query.getOffset());
	}

	@Override
	public Boolean isAbleTo(QueryContextDTO query) throws Exception {
		return (pservice.isAbleTo("MAKE", "BASE" , query.getOwner().toUpperCase().trim()));
	}

}
