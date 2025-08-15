package cl.telemodem.jdbcservice2.domain.types;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import org.apache.calcite.DataContext;
import org.apache.calcite.linq4j.Enumerable;
import org.apache.calcite.linq4j.Linq4j;
import org.apache.calcite.rel.type.RelDataType;
import org.apache.calcite.rel.type.RelDataTypeFactory;
import org.apache.calcite.rex.RexNode;
import org.apache.calcite.schema.FilterableTable;
import org.apache.calcite.schema.impl.AbstractTable;
import org.apache.calcite.sql.type.SqlTypeName;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.springframework.context.ApplicationContext;

import cl.telemodem.jdbcservice2.domain.core.CustomTable;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.services.ProfileService;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import lombok.Getter;

public abstract class ReadTable extends AbstractTable implements FilterableTable, CustomTable {

	public abstract String getComments();
	public abstract Map<String,SqlTypeName> getTypes();
	public abstract List<Object[]> select(DataContext root, List<RexNode> filters);
	@Getter
	protected String tablename;
	
	@Override
	public void setComments(String comments) {
		//not implemented (read only)
	}
	
	protected String owner;
	public ReadTable(String owner,String tablename) {
		this.tablename = tablename;
		this.owner = owner;
	}
	
	@Override
	public Enumerable<@Nullable Object[]> scan(DataContext root, List<RexNode> filters) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var service =  appCtx.getBean("profileService", ProfileService.class);
		var eservice =  appCtx.getBean("engineService", EngineService.class);
		
		if(
			service.isAbleTo("SELECT", owner+"."+tablename, eservice.getOwner().get() ) ||
			service.isAbleTo("SELECT", owner , eservice.getOwner().get() )
		){
			var list1 = this.select(root,filters);
			return Linq4j.asEnumerable(list1);
		} else {
			throw new IllegalAccessError("User not authorized");
		}
	}
	
	public List<Object[]> formatLinkq( List<Map<String,Object>> input) {
		var columnTypes = this.getTypes();
		List<String> columnNames = new ArrayList<>(columnTypes.keySet());
		List<Object[]> returnable = new ArrayList<>();
		for (Iterator<Map<String, Object>> iterator = input.iterator(); iterator.hasNext();) {
			Map<String, Object> map = iterator.next();
			var obj = new Object[columnNames.size()];
			for (int i = 0; i < columnNames.size(); i++) {
				obj[i]= map.get(columnNames.get(i));
			}
			returnable.add(obj);
		}
		return returnable;
	}
	
	@Override
	public RelDataType getRowType(RelDataTypeFactory typeFactory) {
		RelDataTypeFactory.Builder builder2 = typeFactory.builder();
		var types1 = this.getTypes();
		for (Map.Entry<String, SqlTypeName> entry1 : types1.entrySet()) {
			builder2.add(entry1.getKey(), entry1.getValue());
		}
		return builder2.build();
	}
	

}