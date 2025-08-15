package cl.telemodem.jdbcservice2.domain.statements;

import java.sql.SQLException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import cl.telemodem.jdbcservice2.domain.core.DroolsGlobal;
import cl.telemodem.jdbcservice2.domain.core.SqlStatementHandler;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;

@DroolsGlobal
public class RevokeStatement extends SqlStatementHandler {

	@Override
	protected ProviderStatementDTO parse(QueryContextDTO query) throws Exception {
		ProviderStatementDTO result = new ProviderStatementDTO();
	    String revokePattern = 
	        "REVOKE\\s+([A-Z_,\\s]+)\\s+ON\\s+([A-Z0-9_.*]+)\\s+FROM\\s+([A-Z0-9_@'\".*]+)";
	    Pattern pattern = Pattern.compile(revokePattern, Pattern.CASE_INSENSITIVE);
	    Matcher matcher = pattern.matcher(query.getQuery().trim());
	    if (matcher.find()) {
	    	result.setPrivilege(matcher.group(1).trim().toUpperCase());
	    	result.setObject(matcher.group(2).trim().toUpperCase());
	    	result.setGrantee(matcher.group(3).trim().toUpperCase());
	    } else {
	        throw new IllegalArgumentException("Invalid REVOKE syntax: " + query.getQuery().trim());
	    }
	    return result;
	}

	@Override
	protected void run(QueryContextDTO query, ProviderStatementDTO statementDTO) throws SQLException {
		pservice.removePrivilege(statementDTO.getPrivilege().toUpperCase()  ,statementDTO.getObject().toUpperCase(), statementDTO.getGrantee().toUpperCase());
	}

	@Override
	protected Boolean isAbleTo(QueryContextDTO query) throws Exception {
		var result = this.parse(query);
        return (pservice.isAbleTo("REVOKE", result.getObject().toUpperCase(), engine.getOwner().get()));
	}

}
