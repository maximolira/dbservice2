package cl.telemodem.jdbcservice2.domain.schemas;

import org.apache.calcite.schema.impl.ScalarFunctionImpl;

import cl.telemodem.jdbcservice2.domain.catalog.CatalogTable;
import cl.telemodem.jdbcservice2.domain.catalog.ColumnsTable;
import cl.telemodem.jdbcservice2.domain.catalog.DatatypesTable;
import cl.telemodem.jdbcservice2.domain.catalog.PrivilegesTable;
import cl.telemodem.jdbcservice2.domain.catalog.ProcedureTables;
import cl.telemodem.jdbcservice2.domain.catalog.SchemasTable;
import cl.telemodem.jdbcservice2.domain.catalog.TablesTable;
import cl.telemodem.jdbcservice2.domain.procedures.GetEnvProcedure;

public class BaseSchema extends JdbcSchema {

	public BaseSchema() {
		tableMap.put("CATALOG", new CatalogTable("BASE","CATALOG"));
		tableMap.put("SCHEMAS", new SchemasTable("BASE","SCHEMAS"));
		tableMap.put("TABLES", new TablesTable("BASE","TABLES"));
		tableMap.put("PROCEDURES", new ProcedureTables("BASE","PROCEDURES"));
		tableMap.put("COLUMNS", new ColumnsTable("BASE","COLUMNS"));
		tableMap.put("DATATYPES", new DatatypesTable("BASE","DATATYPES"));
		tableMap.put("PRIVILEGES", new PrivilegesTable("BASE", "PRIVILEGES"));
		functionMap.put("GET_ENV", ScalarFunctionImpl.create(GetEnvProcedure.class, "run"));
	} 
	
	
}