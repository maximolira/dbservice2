package cl.telemodem.jdbcservice2.domain.schemas;

import cl.telemodem.jdbcservice2.domain.catalog.SchemasTable;

/**
 * Standard SQL {@code INFORMATION_SCHEMA} alias backed by the same virtual catalog
 * tables as {@code BASE}, plus standard aliases such as {@code SCHEMATA}.
 */
public class InformationSchema extends BaseSchema {

	public InformationSchema() {
		super();
		this.name = "INFORMATION_SCHEMA";
		tableMap.put("SCHEMATA", new SchemasTable());
	}
}
