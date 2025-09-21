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

import cl.telemodem.jdbcservice2.domain.services.ClusterService;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.services.ProfileService;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.log4j.Log4j2;

@Log4j2
public abstract class ReadTable extends AbstractTable implements FilterableTable, CustomTable {

	public abstract String getComments();
	public abstract Map<String,SqlTypeName> getTypes();
	public abstract String getTableType();
	public abstract List<Object[]> select(DataContext root, List<RexNode> filters);
	
	@Getter
	@Setter
	protected String tablename;
	
	@Getter
	@Setter
	protected String owner;
	
	@Override
	public void setComments(String comments) {
		//not implemented (read only)
	}
	
	
	
	
	@Override
	public Enumerable<@Nullable Object[]> scan(DataContext root, List<RexNode> filters) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var service =  appCtx.getBean("profileService", ProfileService.class);
		var eservice =  appCtx.getBean("engineService", EngineService.class);
		var cluster =  appCtx.getBean("clusterService", ClusterService.class);
		if(
			service.isAbleTo("SELECT", owner+"."+tablename, eservice.getOwner().get() ) ||
			service.isAbleTo("SELECT", owner , eservice.getOwner().get() )
		){
			
			if(cluster.isLeader()) {
				log.info("ejecutando select de tabla read only",root);
				var list1 = this.select(root,filters);
				return Linq4j.asEnumerable(list1);	
			} else {
				return Linq4j.asEnumerable(new ArrayList<>());
			}
		} else {
			throw new IllegalAccessError("User not authorized");
		}
	}
	
	public List<Object[]> formatLinkq( List<Map<String,Object>> input) {
		var columnTypes = this.getTypes();
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var engine =  appCtx.getBean("engineService", EngineService.class);
		List<String> columnNames = new ArrayList<>(columnTypes.keySet());
		List<Object[]> returnable = new ArrayList<>();
		for (Iterator<Map<String, Object>> iterator = input.iterator(); iterator.hasNext();) {
			Map<String, Object> map = iterator.next();
			var obj = new Object[columnNames.size()+1];
			for (int i = 0; i < columnNames.size(); i++) {
				String columnname = columnNames.get(i);
				if(columnname.equals("MPP_PARTITION")) {
					obj[i]= engine.getClusterID();
				} else {
					obj[i]= map.get(columnname);	
				}	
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