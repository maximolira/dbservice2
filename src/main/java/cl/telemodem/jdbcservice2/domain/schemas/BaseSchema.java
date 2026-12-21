package cl.telemodem.jdbcservice2.domain.schemas;

import org.apache.calcite.schema.impl.ScalarFunctionImpl;

import cl.telemodem.jdbcservice2.domain.catalog.ApiKeysTable;
import cl.telemodem.jdbcservice2.domain.catalog.CatalogTable;
import cl.telemodem.jdbcservice2.domain.catalog.ColumnsTable;
import cl.telemodem.jdbcservice2.domain.catalog.DatatypesTable;
import cl.telemodem.jdbcservice2.domain.catalog.IndexTable;
import cl.telemodem.jdbcservice2.domain.catalog.PrivilegesTable;
import cl.telemodem.jdbcservice2.domain.catalog.ProcedureTables;
import cl.telemodem.jdbcservice2.domain.catalog.ScheduledTable;
import cl.telemodem.jdbcservice2.domain.catalog.SchemasTable;
import cl.telemodem.jdbcservice2.domain.catalog.ServicesTable;
import cl.telemodem.jdbcservice2.domain.catalog.StatisticsTable;
import cl.telemodem.jdbcservice2.domain.catalog.TablesTable;
import cl.telemodem.jdbcservice2.domain.procedures.functions.CurrentTimestampFunction;
import cl.telemodem.jdbcservice2.domain.procedures.functions.JSONPathFunction;
import cl.telemodem.jdbcservice2.domain.procedures.functions.ToCharDateFunction;
import cl.telemodem.jdbcservice2.domain.procedures.functions.ToCharTimestampFunction;
import cl.telemodem.jdbcservice2.domain.procedures.functions.ToDateFunction;
import cl.telemodem.jdbcservice2.domain.procedures.functions.ToTimestampFunction;
import cl.telemodem.jdbcservice2.domain.procedures.functions.XPathFunction;
import cl.telemodem.jdbcservice2.domain.procedures.sp.CompactProcedure;
import cl.telemodem.jdbcservice2.domain.procedures.sp.CreateApiKeyProcedure;
import cl.telemodem.jdbcservice2.domain.procedures.sp.DagExecutorProcedure;
import cl.telemodem.jdbcservice2.domain.procedures.sp.DeleteApiKeyProcedure;
import cl.telemodem.jdbcservice2.domain.procedures.sp.DeleteProcedure;
import cl.telemodem.jdbcservice2.domain.procedures.sp.DiskUsageProcedure;
import cl.telemodem.jdbcservice2.domain.procedures.sp.GetEnvProcedure;
import cl.telemodem.jdbcservice2.domain.procedures.sp.GetPropProcedure;
import cl.telemodem.jdbcservice2.domain.procedures.sp.LoadSnapshotProcedure;
import cl.telemodem.jdbcservice2.domain.procedures.sp.MemoryUsageProcedure;
import cl.telemodem.jdbcservice2.domain.procedures.sp.RegisterServiceProcedure;
import cl.telemodem.jdbcservice2.domain.procedures.sp.SaveSnapshotProcedure;
import cl.telemodem.jdbcservice2.domain.procedures.sp.ScheduleProcedure;
import cl.telemodem.jdbcservice2.domain.procedures.sp.ShowProcedure;
import cl.telemodem.jdbcservice2.domain.procedures.sp.UnscheduleProcedure;

public class BaseSchema extends JdbcSchema {

	@SuppressWarnings("null")
	public BaseSchema() {
		tableMap.put("CATALOG", new CatalogTable());
		tableMap.put("SCHEMAS", new SchemasTable());
		tableMap.put("TABLES", new TablesTable());
		tableMap.put("PROCEDURES", new ProcedureTables());
		tableMap.put("COLUMNS", new ColumnsTable());
		tableMap.put("DATATYPES", new DatatypesTable());
		tableMap.put("PRIVILEGES", new PrivilegesTable());
		tableMap.put("SCHEDULED", new ScheduledTable());
		tableMap.put("INDEXES", new IndexTable());
		tableMap.put("SERVICES", new ServicesTable());
		tableMap.put("API_KEYS", new ApiKeysTable());
		tableMap.put("STATISTICS", new StatisticsTable());
		procedures.put("BASE.GET_PROP", new GetPropProcedure());
		procedures.put("BASE.GET_ENV", new GetEnvProcedure());
		procedures.put("BASE.COMPACT", new CompactProcedure());
		procedures.put("BASE.SCHEDULE", new ScheduleProcedure());
		procedures.put("BASE.UNSCHEDULE", new UnscheduleProcedure());
		procedures.put("BASE.SHOW_PROCEDURE", new ShowProcedure());
		procedures.put("BASE.DELETE_PROCEDURE", new DeleteProcedure());
		procedures.put("BASE.MEMORY_USAGE", new MemoryUsageProcedure());
		procedures.put("BASE.DISK_USAGE", new DiskUsageProcedure());
		procedures.put("BASE.REGISTER_SERVICE", new RegisterServiceProcedure());
		procedures.put("BASE.CREATE_API_KEY", new CreateApiKeyProcedure());
		procedures.put("BASE.DELETE_API_KEY", new DeleteApiKeyProcedure());
		procedures.put("BASE.SAVE_SNAPSHOT", new SaveSnapshotProcedure());
		procedures.put("BASE.LOAD_SNAPSHOT", new LoadSnapshotProcedure());
		procedures.put("BASE.LOAD_SNAPSHOT", new DagExecutorProcedure());
		procedures.put("BASE.DAG_EXECUTE", new DagExecutorProcedure());
		functionMap.put("JSONPATH", ScalarFunctionImpl.create(JSONPathFunction.class, "run"));
		functionMap.put("XPATH", ScalarFunctionImpl.create(XPathFunction.class, "run"));
		functionMap.put("TO_DATE", ScalarFunctionImpl.create(ToDateFunction.class, "run"));
		functionMap.put("TO_TIMESTAMP", ScalarFunctionImpl.create(ToTimestampFunction.class, "run"));
		functionMap.put("TO_CHAR",ScalarFunctionImpl.create(ToCharDateFunction.class, "run"));
		functionMap.put("TO_CHAR",ScalarFunctionImpl.create(ToCharTimestampFunction.class, "run"));
		functionMap.put("CURRENT_TMSTMP",ScalarFunctionImpl.create(CurrentTimestampFunction.class, "run"));
	} 
	
	
}