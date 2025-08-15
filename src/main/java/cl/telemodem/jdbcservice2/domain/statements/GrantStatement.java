package cl.telemodem.jdbcservice2.domain.statements;

import java.sql.SQLException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import cl.telemodem.jdbcservice2.domain.core.DroolsGlobal;
import cl.telemodem.jdbcservice2.domain.core.SqlStatementHandler;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;


@DroolsGlobal
public class GrantStatement extends SqlStatementHandler{

	@Override
	protected ProviderStatementDTO parse(QueryContextDTO query) throws Exception {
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
	protected void run(QueryContextDTO query, ProviderStatementDTO statementDTO) throws SQLException {
		pservice.addPrivilege(statementDTO.getPrivilege().toUpperCase()  ,statementDTO.getObject().toUpperCase(), statementDTO.getGrantee().toUpperCase());
	}

	@Override
	protected Boolean isAbleTo(QueryContextDTO query) throws Exception {
		var result = this.parse(query);
        return (pservice.isAbleTo("GRANT", result.getObject().toUpperCase(), engine.getOwner().get()));
	}

}
