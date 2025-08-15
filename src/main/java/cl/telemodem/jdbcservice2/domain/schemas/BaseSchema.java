package cl.telemodem.jdbcservice2.domain.schemas;

import org.apache.calcite.schema.impl.ScalarFunctionImpl;

import cl.telemodem.jdbcservice2.domain.catalog.CatalogTable;
import cl.telemodem.jdbcservice2.domain.catalog.ColumnsTable;
import cl.telemodem.jdbcservice2.domain.catalog.DatatypesTable;
import cl.telemodem.jdbcservice2.domain.catalog.PrivilegesTable;
import cl.telemodem.jdbcservice2.domain.catalog.ProcedureTables;
import cl.telemodem.jdbcservice2.domain.catalog.SchemasTable;
import cl.telemodem.jdbcservice2.domain.catalog.TablesTable;
import cl.telemodem.jdbcservice2.domain.procedures.functions.JSONPathFunction;
import cl.telemodem.jdbcservice2.domain.procedures.functions.XPathFunction;
import cl.telemodem.jdbcservice2.domain.procedures.sp.DeleteProcedure;
import cl.telemodem.jdbcservice2.domain.procedures.sp.GetEnvProcedure;
import cl.telemodem.jdbcservice2.domain.procedures.sp.GetPropProcedure;
import cl.telemodem.jdbcservice2.domain.procedures.sp.ShowProcedure;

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
		functionMap.put("GET_PROP", ScalarFunctionImpl.create(GetPropProcedure.class, "run"));
		functionMap.put("JSONPATH", ScalarFunctionImpl.create(JSONPathFunction.class, "run"));
		functionMap.put("XPATH", ScalarFunctionImpl.create(XPathFunction.class, "run"));
		functionMap.put("SHOW_PROCEDURE", ScalarFunctionImpl.create(ShowProcedure.class, "run"));
		functionMap.put("DELETE_PROCEDURE", ScalarFunctionImpl.create(DeleteProcedure.class, "run"));
	} 
	
	
}