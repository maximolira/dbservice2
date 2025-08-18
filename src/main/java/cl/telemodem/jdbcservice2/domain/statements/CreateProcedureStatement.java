package cl.telemodem.jdbcservice2.domain.statements;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import cl.telemodem.jdbcservice2.domain.core.DroolsGlobal;
import cl.telemodem.jdbcservice2.domain.core.SqlStatementHandler;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.model.StatementDTO;

@DroolsGlobal
public class CreateProcedureStatement extends SqlStatementHandler{

	@Override
	protected ProviderStatementDTO parse(StatementDTO query) throws Exception {
		String procedureName = null;
		String procedureBody = null;
		ProviderStatementDTO dto = new ProviderStatementDTO();
        Pattern pattern = Pattern.compile("(CREATE|REPLACE) PROCEDURE\\s+([\\w\\.]+)", Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(query.getQuery());
        if (matcher.find()) {
            procedureName = matcher.group(2);
        }
        var targetn = procedureName.split("\\.")[0];
        var procName = procedureName.split("\\.")[1];
        int beginIndex = query.getQuery().indexOf("BEGIN");
        int endIndex = query.getQuery().lastIndexOf("END");
        if (beginIndex > -1 && endIndex > beginIndex) {
            procedureBody = query.getQuery().substring(beginIndex + 5, endIndex).trim();
        } else {
        	throw new IllegalArgumentException("Invalid Procedure");
        }
        dto.setCreator(targetn);
        dto.setProcName(procName);
        dto.setProcBody(procedureBody);
		return dto;
	}

	@Override
	protected void run(StatementDTO query, ProviderStatementDTO statementDTO) throws Exception {
		procedures.createProcedure(statementDTO.getCreator(), statementDTO.getProcName(), statementDTO.getProcBody(),query.getOffset());
	}

	@Override
	public Boolean isAbleTo(QueryContextDTO query) throws Exception {
		StatementDTO dto = modelMapper.map(query, StatementDTO.class);
		var dto1 = this.parse(dto);
		return (pservice.isAbleTo("CREATE_PROCEDURE",dto1.getCreator(),engine.getOwner().get()));
	}

}
