package cl.telemodem.jdbcservice2.domain.statements;

import java.sql.SQLException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import cl.telemodem.jdbcservice2.domain.core.DroolsGlobal;
import cl.telemodem.jdbcservice2.domain.core.SqlStatementHandler;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.model.StatementDTO;


@DroolsGlobal
public class GrantStatement extends SqlStatementHandler{

	@Override
	protected ProviderStatementDTO parse(StatementDTO query) throws Exception {
		ProviderStatementDTO result = new ProviderStatementDTO();
        String grantPattern = 
            "GRANT\\s+([A-Z_,\\s]+)\\s+ON\\s+([A-Z0-9_.*]+)\\s+TO\\s+([A-Z0-9_@'\".*]+)";
        
        Pattern pattern = Pattern.compile(grantPattern, Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(query.getQuery().trim());

        if (matcher.find()) {
            result.setPrivilege(matcher.group(1).trim());
            result.setObject(matcher.group(2).trim());
            result.setGrantee(matcher.group(3).trim());
            return result;
        } else {
        	throw new IllegalArgumentException("Invalid GRANT syntax: " + query.getQuery());
        }
	}

	@Override
	protected void run(StatementDTO query, ProviderStatementDTO statementDTO,QueryContextDTO context) throws SQLException {
		pservice.addPrivilege(statementDTO.getPrivilege().toUpperCase()  ,statementDTO.getObject().toUpperCase(), statementDTO.getGrantee().toUpperCase(),query.getOffset());
	}

	@Override
	public Boolean isAbleTo(QueryContextDTO query) throws Exception {
		StatementDTO dto = modelMapper.map(query, StatementDTO.class);
		var result = this.parse(dto);
        return (pservice.isAbleTo("GRANT", result.getObject().toUpperCase(), result.getGrantee()));
	}

}
