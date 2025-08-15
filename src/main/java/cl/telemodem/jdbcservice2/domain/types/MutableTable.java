package cl.telemodem.jdbcservice2.domain.types;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiPredicate;

import org.apache.calcite.config.CalciteConnectionConfig;
import org.apache.calcite.jdbc.JavaTypeFactoryImpl;
import org.apache.calcite.linq4j.Enumerator;
import org.apache.calcite.linq4j.Linq4j;
import org.apache.calcite.linq4j.QueryProvider;
import org.apache.calcite.linq4j.Queryable;
import org.apache.calcite.linq4j.tree.Expression;
import org.apache.calcite.plan.RelOptCluster;
import org.apache.calcite.plan.RelOptTable;
import org.apache.calcite.prepare.Prepare.CatalogReader;
import org.apache.calcite.rel.RelNode;
import org.apache.calcite.rel.core.TableModify;
import org.apache.calcite.rel.core.TableModify.Operation;
import org.apache.calcite.rel.logical.LogicalTableModify;
import org.apache.calcite.rel.type.RelDataType;
import org.apache.calcite.rel.type.RelDataTypeFactory;
import org.apache.calcite.rel.type.RelProtoDataType;
import org.apache.calcite.rex.RexNode;
import org.apache.calcite.schema.ModifiableTable;
import org.apache.calcite.schema.Schema;
import org.apache.calcite.schema.SchemaPlus;
import org.apache.calcite.schema.Schemas;
import org.apache.calcite.schema.Statistic;
import org.apache.calcite.schema.Statistics;
import org.apache.calcite.schema.Table;
import org.apache.calcite.schema.Schema.TableType;
import org.apache.calcite.schema.impl.AbstractTableQueryable;
import org.apache.calcite.sql.SqlCall;
import org.apache.calcite.sql.SqlNode;
import org.apache.calcite.sql.type.SqlTypeName;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.springframework.context.ApplicationContext;

import com.google.common.collect.Multimap;

import cl.telemodem.jdbcservice2.domain.core.CustomTable;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.services.ProfileService;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import cl.telemodem.jdbcservice2.domain.core.Condition;
import lombok.Getter;
import net.sf.jsqlparser.statement.alter.AlterExpression;

public abstract class MutableTable implements ModifiableTable, CustomTable {

	private final RelProtoDataType protoRowType;
	
	@Getter
	protected final Map<String, SqlTypeName> columnSchema;
	protected String tablename;
	protected String owner;
	protected String comments;
	protected abstract List<Object[]> select(List<String> columns);
	public abstract Map<String, SqlTypeName> getTypes();
	public abstract void deleteAll();
	public abstract void delete(Multimap<Condition.Operator,Condition> conditions);
	public abstract void insert(List<Map<String, Object>> newRow);
	public abstract void update(Multimap<Condition.Operator,Condition> conditions, List<Map<String, Object>> updatedData);
	public abstract void alterAdd(AlterExpression expr);
	public abstract void alterRemove(AlterExpression expr);
	
	@SuppressWarnings({ "unchecked", "rawtypes" })
	protected BiPredicate<Condition, Map<String, Object>> comparator = (cond, row1) -> {
	    Object rowValue = row1.get(cond.getColumn());
	    Object condValue = cond.getValue();
	    switch (cond.getOperator()) {
	        case EQ: return Objects.equals(rowValue, condValue);
	        case NEQ: return !Objects.equals(rowValue, condValue);
	        case LT: return ((Comparable) rowValue).compareTo(condValue) < 0;
	        case LTE: return ((Comparable) rowValue).compareTo(condValue) <= 0;
	        case GT: return ((Comparable) rowValue).compareTo(condValue) > 0;
	        case GTE: return ((Comparable) rowValue).compareTo(condValue) >= 0;
	        case LIKE:
	            return rowValue != null && rowValue.toString().matches(condValue.toString().replace("%", ".*"));
	        case ILIKE:
	            return rowValue != null && rowValue.toString().toLowerCase()
	                   .matches(condValue.toString().toLowerCase().replace("%", ".*"));
	        default: return false;
	    }
	};
	
	
	
	@Override
	public String getComments() {
		return comments;
	}
	
	protected List<Object[]> getRows(List<String> columns) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var cservice =  appCtx.getBean("engineService", EngineService.class);
		var service =  appCtx.getBean("profileService", ProfileService.class);
		if(
				service.isAbleTo("SELECT", owner+"."+tablename, cservice.getOwner().get() ) ||
				service.isAbleTo("SELECT", owner,cservice.getOwner().get())
		){
			return this.select(columns);	
		} else {
			throw new RuntimeException("unauthorized");
		}
	}
	protected void deleteRow(Multimap<Condition.Operator,Condition> conditions) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var service =  appCtx.getBean("profileService", ProfileService.class);
		var cservice =  appCtx.getBean("engineService", EngineService.class);
		if(
				service.isAbleTo("DELETE", owner+"."+tablename, cservice.getOwner().get() ) ||
				service.isAbleTo("DELETE", owner,cservice.getOwner().get())
		){
			this.delete(conditions);
		}  else {
			throw new RuntimeException("unauthorized");
		}
	}
	protected void insertNewRow(List<Map<String, Object>> newRow) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var service =  appCtx.getBean("profileService", ProfileService.class);
		var cservice =  appCtx.getBean("engineService", EngineService.class);
		if(
				service.isAbleTo("INSERT", owner+"."+tablename, cservice.getOwner().get() ) ||
				service.isAbleTo("INSERT", owner,cservice.getOwner().get() )
		){
			this.insert(newRow);
		} else {
			throw new RuntimeException("unauthorized");
		}
	}
	protected void updateRow(Multimap<Condition.Operator,Condition> conditions, List<Map<String, Object>> updatedData) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var service =  appCtx.getBean("profileService", ProfileService.class);
		var cservice =  appCtx.getBean("engineService", EngineService.class);
		if(
				service.isAbleTo("UPDATE", owner+"."+tablename, cservice.getOwner().get() ) ||
				service.isAbleTo("UPDATE", owner,cservice.getOwner().get() )
		){
			this.update(conditions, updatedData);
		} else {
			throw new RuntimeException("unauthorized");
		}
	}
	protected List<Object[]> selectRowsFrom(List<Map<String, Object>> data) {
	    List<Object[]> rows = new ArrayList<>();
	    Integer counter = 0;
	    for (Map<String, Object> map : data) {
	        Object[] row = new Object[columnSchema.size()+1];
	        int colIndex = 0;
	        for (Map.Entry<String, SqlTypeName> entry : columnSchema.entrySet()) {
	            String columnName = entry.getKey().toUpperCase(); // Convertir la clave a mayúsculas
	            SqlTypeName columnType = entry.getValue();
	            row[colIndex] = this.extractValue(map.get(columnName),columnType);
	            colIndex++;
	        }
	        rows.add(row);
	        counter ++;
	    }
	    return rows;
	}
	protected Object extractValue(Object object,SqlTypeName columnType) {
		if(object instanceof Long) {
			object = ((Long) object).intValue();
		}
		return object;
	}
	
	@SuppressWarnings("deprecation")
	public MutableTable(String owner,String tablename,Map<String, SqlTypeName> columnSchema) {
		this.columnSchema = columnSchema;
		this.tablename = tablename;
		this.owner = owner;
		this.protoRowType = typeFactory -> {
			var builder = typeFactory.builder();
		    for (Map.Entry<String, SqlTypeName> entry : columnSchema.entrySet()) {
		    	builder.add(entry.getKey(), entry.getValue()).nullable(true);
		    }
		    
		    return builder.build();
		};
	}
	
	@Override
	public Type getElementType() {
		return Object[].class;
	}
	
	@SuppressWarnings("rawtypes")
	@Override
	public Expression getExpression(SchemaPlus schema, String tableName, Class clazz) {
		 return Schemas.tableExpression(schema, getElementType(),tableName, clazz);
	}
	
	@Override
	public RelDataType getRowType(RelDataTypeFactory typeFactory) {
		return protoRowType.apply(typeFactory);
	}

	@Override
	public Statistic getStatistic() {
		return Statistics.UNKNOWN;
	}

	@Override
	public TableType getJdbcTableType() {
		return Schema.TableType.TABLE;
	}

	@Override
	public boolean isRolledUp(String column) {
		return false;
	}

	@Override
	public boolean rolledUpColumnValidInsideAgg(String column, SqlCall call, @Nullable SqlNode parent,
			@Nullable CalciteConnectionConfig config) {
		return false;
	}
	@SuppressWarnings("rawtypes")
	@Override
	public @Nullable Collection getModifiableCollection() {
		var keys = new ArrayList<String>(columnSchema.keySet());
		return this.getRows(keys);
	}
    @Override
	public <T> Queryable<T> asQueryable(QueryProvider queryProvider, SchemaPlus schema, String tableName) {
        Table table = schema.getTable(tableName);
        List<String> columns = new ArrayList<>();
        if (table instanceof ModifiableTable) {
            RelDataType rowType = table.getRowType(new JavaTypeFactoryImpl());
            rowType.getFieldList().forEach(field -> 
                columns.add(field.getName())
            );
        }
    	var rows = this.getRows(columns);
    	return new AbstractTableQueryable<T>(queryProvider, schema, this,
		        tableName) {
		      @SuppressWarnings("unchecked")
			@Override public Enumerator<T> enumerator() {  
		    	return (Enumerator<T>) Linq4j.enumerator(rows);
		      }
		 };
	}
    @Override
    public TableModify toModificationRel(RelOptCluster cluster, RelOptTable table, CatalogReader catalogReader,
            RelNode child, Operation operation, @Nullable List<String> updateColumnList,
            @Nullable List<RexNode> sourceExpressionList, boolean flattened) {     
        return LogicalTableModify.create(table, catalogReader, child, operation, updateColumnList, sourceExpressionList, flattened);
    }
	
    
    public Map<String, Object> getDataType(String columnName) {
    	SqlTypeName expectedType = columnSchema.get(columnName);
    	ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
	    EngineService engineService = appCtx.getBean(EngineService.class);
        return engineService.supportedDataTypes().stream()
                .filter(t -> t.get("calciteType").equals(expectedType.toString()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Tipo de dato no soportado para columna: " + columnName));
    }
    
}
