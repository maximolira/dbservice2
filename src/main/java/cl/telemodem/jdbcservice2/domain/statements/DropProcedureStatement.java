package cl.telemodem.jdbcservice2.domain.statements;

import cl.telemodem.jdbcservice2.domain.core.DroolsGlobal;
import cl.telemodem.jdbcservice2.domain.core.SqlStatementHandler;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.model.StatementDTO;


@DroolsGlobal
public class DropProcedureStatement extends SqlStatementHandler {

	@Override
	protected ProviderStatementDTO parse(StatementDTO query) throws Exception {
		ProviderStatementDTO dto = new ProviderStatementDTO();
		String clean = query.getQuery().trim().replace(";", "");
        String[] parts = clean.split("\\s+");
        if (parts.length >= 3 && parts[0].equalsIgnoreCase("DROP") && parts[1].equalsIgnoreCase("PROCEDURE")) {
            String[] nameParts = parts[2].split("\\.");
            String schema = nameParts.length > 1 ? nameParts[0] : engine.getOwner().get().trim().toUpperCase();
            String procedure = nameParts.length > 1 ? nameParts[1] : nameParts[0];
            dto.setProcedureName(procedure);
		    dto.setSchema(schema);
		    return dto;
        } else {
			 throw new IllegalArgumentException("procedure not found");
		 }
	}

	@Override
	protected void run(StatementDTO query, ProviderStatementDTO statementDTO, QueryContextDTO context)
			throws Exception {
		procedures.dropProcedure(statementDTO.getSchema().trim().toUpperCase(), statementDTO.getProcedureName().trim().toUpperCase());
	}

	@Override
	public Boolean isAbleTo(QueryContextDTO query) throws Exception {
		StatementDTO dto = modelMapper.map(query, StatementDTO.class);
		var dto1 = this.parse(dto);
		return (pservice.isAbleTo("DROP_PROCEDURE",dto1.getSchema(),engine.getOwner().get()));
	}

}
