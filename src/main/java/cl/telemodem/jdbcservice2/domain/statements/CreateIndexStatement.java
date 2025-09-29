package cl.telemodem.jdbcservice2.domain.statements;

import org.apache.calcite.schema.Table;

import cl.telemodem.jdbcservice2.domain.core.DroolsGlobal;
import cl.telemodem.jdbcservice2.domain.core.SqlStatementHandler;
import cl.telemodem.jdbcservice2.domain.index.Index;
import cl.telemodem.jdbcservice2.domain.index.bplustree.BPlusTree;
import cl.telemodem.jdbcservice2.domain.index.clustered.ClusteredColumnIndexLazy;
import cl.telemodem.jdbcservice2.domain.model.IndexDTO;
import cl.telemodem.jdbcservice2.domain.model.ProviderStatementDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.model.StatementDTO;
import cl.telemodem.jdbcservice2.domain.types.SaveableMutableTable;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.BinDataProvider;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.HashMapDataProvider;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.create.index.CreateIndex;


@DroolsGlobal
public class CreateIndexStatement extends SqlStatementHandler {

	@Override
	protected ProviderStatementDTO parse(StatementDTO query) throws Exception {
		ProviderStatementDTO returnable = new ProviderStatementDTO();
		Statement stmt = CCJSqlParserUtil.parse(query.getQuery());
		CreateIndex ci = (CreateIndex) stmt;
		if(ci.getTable().getFullyQualifiedName().contains(".")) {
			var to = ci.getTable().getFullyQualifiedName().split("\\.")[0];
			var tablename = ci.getTable().getFullyQualifiedName().split("\\.")[1];
			returnable.setSchema(to);
			returnable.setTable(tablename);
		} else {
			var tablename = ci.getTable().getFullyQualifiedName();
			returnable.setSchema(engine.getOwner().get().trim().toUpperCase());
			returnable.setTable(tablename);
		}
		var columns = ci.getIndex().getColumnsNames();
		if(columns.size() > 1) {
			throw new IllegalArgumentException("multi columns index not supported");
		}
		returnable.setColumname(columns.getFirst());
		returnable.setIndexName(ci.getIndex().getName());
		return returnable;
	}

	@Override
	@SuppressWarnings({ "rawtypes", "unchecked" })
	protected void run(StatementDTO query, ProviderStatementDTO statementDTO,QueryContextDTO context) throws Exception {
		var schema = engine.getAllSchemas().get(statementDTO.getSchema().toUpperCase());
        if(schema.getLastReadOffset()	<= query.getOffset()) {        
	        if(schema.getTableMap().containsKey(statementDTO.getTable().toUpperCase().trim())) {
	        	var table = (SaveableMutableTable) schema.getTableMap().get(statementDTO.getTable().toUpperCase().trim());
	        	Index indexAlgo = null;
				if((table.getProvider() instanceof BinDataProvider) || ((table.getProvider() instanceof HashMapDataProvider))){
					indexAlgo = new BPlusTree<>();
				} else {
					indexAlgo = new ClusteredColumnIndexLazy();
				}
				indexAlgo.setName(statementDTO.getIndexName().trim().toUpperCase());
				var indexdto = new IndexDTO();
				indexdto.setKey(statementDTO.getIndexName().trim().toUpperCase());
				indexdto.setValue(statementDTO.getColumname().trim().toUpperCase());
				var dtype = table.getColumnSchema().get(statementDTO.getColumname().trim().toUpperCase());
				indexAlgo.setDatatype(dtype);
				table.getIndexesList().add(indexdto);
				table.addIndex(indexdto,indexAlgo);
				table.getBox().put(statementDTO.getColumname().trim().toUpperCase(),(Index) indexAlgo );
				schema.getTableMap().put(statementDTO.getTable().toUpperCase().trim(), (Table) table);
				schema.setLastReadOffset(query.getOffset());
				engine.getAllSchemas().put(statementDTO.getSchema().toUpperCase(), schema);
	        }
        }
	}

	@Override
	public Boolean isAbleTo(QueryContextDTO query) throws Exception {
		Statement stmt = CCJSqlParserUtil.parse(query.getQuery());
		CreateIndex ci = (CreateIndex) stmt;
		if(ci.getTable().getFullyQualifiedName().contains(".")) {
			var to = ci.getTable().getFullyQualifiedName().split("\\.")[0];
			return (pservice.isAbleTo("CREATE", to,  query.getOwner().toUpperCase().trim()));	
		} else {
			return (pservice.isAbleTo("CREATE", query.getOwner().toUpperCase().trim(),  query.getOwner().toUpperCase().trim()));
		}
	}
}
