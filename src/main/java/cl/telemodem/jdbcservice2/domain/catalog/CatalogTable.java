package cl.telemodem.jdbcservice2.domain.catalog;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.apache.calcite.DataContext;
import org.apache.calcite.rex.RexNode;
import org.apache.calcite.sql.type.SqlTypeName;

import cl.telemodem.jdbcservice2.domain.types.ReadTable;

public class CatalogTable extends ReadTable {

	public CatalogTable() {
		this.owner = "BASE";
		this.tablename = "CATALOG";
	}
	
	@Override
	public List<Object[]> select(DataContext root,List<RexNode> filters) {
		List<Object[]> list = new ArrayList<>();
		Object[] row = new Object[1];
		row[0] = "BASE";
		list.add(row);
		return list;
	}
	

	@Override
	public Map<String, SqlTypeName> getTypes() {
		return Map.of("TABLE_CAT", SqlTypeName.VARCHAR);
	}

	@Override
	public String getComments() {
		return "Tabla con el CATALOGO";
	}

	@Override
	public String getTableType() {
		return "TABLE";
	}

	
}