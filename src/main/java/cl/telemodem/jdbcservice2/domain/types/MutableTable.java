package cl.telemodem.jdbcservice2.domain.types;

import java.io.Serializable;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.BiPredicate;
import java.util.stream.Collectors;
import cl.telemodem.jdbcservice2.domain.core.StreamingEnumerator;
import org.apache.calcite.DataContext;
import org.apache.calcite.config.CalciteConnectionConfig;
import org.apache.calcite.jdbc.JavaTypeFactoryImpl;
import org.apache.calcite.linq4j.AbstractEnumerable;
import org.apache.calcite.linq4j.Enumerable;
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
import org.apache.calcite.rel.type.RelDataTypeField;
import org.apache.calcite.rel.type.RelProtoDataType;
import org.apache.calcite.rex.RexCall;
import org.apache.calcite.rex.RexInputRef;
import org.apache.calcite.rex.RexLiteral;
import org.apache.calcite.rex.RexNode;
import org.apache.calcite.schema.FilterableTable;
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
import cl.telemodem.jdbcservice2.domain.core.MetricsAspect;
import cl.telemodem.jdbcservice2.domain.core.QueryContextConfiguration;
import com.google.common.collect.Multimap;

import cl.telemodem.jdbcservice2.domain.core.GenericConverter;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.services.ProfileService;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import cl.telemodem.jdbcservice2.application.output.DataProviderOutputPort;
import cl.telemodem.jdbcservice2.domain.core.ConcurrentLRUCache;
import cl.telemodem.jdbcservice2.domain.core.Condition;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.log4j.Log4j2;
import net.sf.jsqlparser.statement.alter.AlterExpression;

@Log4j2
public abstract class MutableTable implements ModifiableTable, CustomTable,FilterableTable, Serializable {


	private static final long serialVersionUID = 1L;

	@Getter
	@Setter
	private RelProtoDataType protoRowType;
	
	@Getter
	@Setter
	protected Map<String, SqlTypeName> columnSchema;
	@Getter
	@Setter
	protected String tablename;
	@Getter
	@Setter
	protected String owner1;
	protected String comments;
	public abstract List<Map<String, Object>> select(List<String> columns, int offset, int chunkSize, Long snapshotId);
	public abstract List<Object[]> select(List<String> columns, Long snapshotId, List<Condition> cond);
	public abstract Map<String, SqlTypeName> getTypes();
	public abstract void deleteAll();
	public abstract String getTableType();
	public abstract void attach(DataProviderOutputPort mode);
	public abstract void unattach();
	public abstract void compact();
	public abstract Integer delete(Multimap<Condition.Operator,Condition> conditions);
	public abstract Map<String,Integer> insert(List<Map<String, Object>> newRow);
	public abstract Integer update(Multimap<Condition.Operator,Condition> conditions, List<Map<String, Object>> updatedData);
	public abstract void alterAdd(AlterExpression expr);
	public abstract void alterRemove(AlterExpression expr);
	@Getter
	protected transient ConcurrentLRUCache<String, List<Map<String,Object>>> cache = new ConcurrentLRUCache<>(1500);

	@Getter
	private ConcurrentMap<String,Integer> autonumbers = new ConcurrentHashMap<>();	
	
	@Getter
	protected final Map<String, Map<String,Object>> triggers = new HashMap<>();
	
	public List<Map<String, Object>> handleSelect(List<String> columns, int offset, int chunkSize, Long snapshotId) {
	    ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
	    var engine = appCtx.getBean("engineService", EngineService.class);
	    var metricsAspect = appCtx.getBean("metricsAspect", MetricsAspect.class);

	    // Clave de cache completa: snapshotId + offset + chunkSize + columnas
	    String cacheKey = snapshotId + ":" + offset + ":" + chunkSize + ":" + String.join(",", columns);

	    if (engine.getCacheLruActive()) {
	        // computeIfAbsent asegura concurrencia y evita que múltiples hilos ejecuten la misma consulta
	        return cache.computeIfAbsent(cacheKey, k -> metricsAspect.runWithMetrics(
	            () -> this.select(columns, offset, chunkSize, snapshotId),
	            "cl.telemodem.jdbcservice2.domain.types.SaveableMutableTable",
	            "select"
	        ));
	    } else {
	        // Sin cache
	        return metricsAspect.runWithMetrics(
	            () -> this.select(columns, offset, chunkSize, snapshotId),
	            "cl.telemodem.jdbcservice2.domain.types.SaveableMutableTable",
	            "select"
	        );
	    }
	}

	
	
	@SuppressWarnings({ "unchecked", "rawtypes" })
	protected transient BiPredicate<Condition, Map<String, Object>> comparator = (cond, row1) -> {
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
	
	public void setTableComments(String comments) {
		this.comments = comments;
	}
	
	protected Enumerator<Object[]> getStreamingEnumerator(List<String> columns,  Long snapshotId, List<Condition> cond) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var cservice =  appCtx.getBean("engineService", EngineService.class);
		var service =  appCtx.getBean("profileService", ProfileService.class);
		Integer chunkSize = cservice.getChunkSize();
		if(
				service.isAbleTo("SELECT", owner1.trim().toUpperCase()+"."+tablename.trim().toUpperCase(), cservice.getOwner().get() ) ||
				service.isAbleTo("SELECT", owner1.trim().toUpperCase(),cservice.getOwner().get())
		){
			return new StreamingEnumerator(this, columns, chunkSize,snapshotId);
		} else {
			throw new RuntimeException("unauthorized");
		}
		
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
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
    	var engine =  appCtx.getBean("engineService", EngineService.class);
    	var metricsAspect =  appCtx.getBean("metricsAspect", MetricsAspect.class);
		long snapshotId = QueryContextConfiguration.getQuery().getSnapshotId();
		var keys = new ArrayList<>(columnSchema.keySet());
	    List<Map<String, Object>> allRows = new ArrayList<>();
	    int offset = 0;
	    int chunkSize = engine.getChunkSize(); 	    
	    List<Map<String, Object>> chunk;
	    do {
	        final int currentOffset = offset;
	        chunk = metricsAspect.runWithMetrics(
	            () -> this.select(keys, currentOffset, chunkSize, snapshotId),
	            "cl.telemodem.jdbcservice2.domain.types.SaveableMutableTable",
	            "select"
	        );
	        allRows.addAll(chunk);
	        offset += chunk.size();
	    } while (!chunk.isEmpty());

	    return allRows;
	}
    
	@Override
	public Enumerable<@Nullable Object[]> scan(DataContext root, List<RexNode> filters){
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var metricsAspect =  appCtx.getBean("metricsAspect", MetricsAspect.class);
		Long snapshotId = QueryContextConfiguration.getQuery().getSnapshotId();
		RelDataType rowType = this.getRowType(new JavaTypeFactoryImpl());
		List<String> columns = rowType.getFieldList()
                .stream()
                .map(RelDataTypeField::getName)
                .collect(Collectors.toList());
		List<Condition> indexesToApply = new ArrayList<>();
		for (RexNode rex : filters) {
		    if (rex instanceof RexCall) {
		        RexCall call = (RexCall) rex;
		        String nameOp = null;
	        	String colName = null;
	        	Object value = null;
		        for (RexNode operand : call.getOperands()) {
		        	if (operand instanceof RexInputRef) {
		                int index = ((RexInputRef) operand).getIndex();
		                nameOp = call.getOperator().getName();
		                colName = rowType.getFieldList().get(index).getName();
		            }
		            if (operand instanceof RexLiteral) {
		            	 RexLiteral literal = (RexLiteral) call.getOperands().get(1);
		            	 RelDataTypeField field = rowType.getField(colName, false, false);
		            	 SqlTypeName colType = field.getType().getSqlTypeName();
		            	 value = this.convertLiteral(literal, colType);
		            }
		            if(colName != null && nameOp != null & value != null) {
		            	if(this.hasValidIndex(colName))
		            		indexesToApply.add(new Condition(colName, Condition.Operator.valueOfSymbol(nameOp), value));	
		            }
		        }
		    }
		}
		Enumerable<@Nullable Object[]> localEnumerable;
		if(!indexesToApply.isEmpty()) {
			var list1 = metricsAspect.runWithMetrics(
			        () -> {
			        	return this.select(columns, snapshotId, indexesToApply);
			        },
			        "cl.telemodem.jdbcservice2.domain.types.SaveableMutableTable",
			        "select"
			);
			localEnumerable = Linq4j.asEnumerable(list1);	
		} else {
			try {
				Enumerator<Object[]> streamingEnumerator = getStreamingEnumerator(columns,snapshotId,null);
				localEnumerable = new AbstractEnumerable<Object[]>() {
			        @Override
			        public Enumerator<Object[]> enumerator() {
			            return streamingEnumerator;
			        }
			    };	
			} catch (Exception e) {
				localEnumerable = Linq4j.asEnumerable(new ArrayList<>());
			}
			
		}

		return withRemotePartitionsIfDistributed(localEnumerable, columns);
	}

	private Enumerable<@Nullable Object[]> withRemotePartitionsIfDistributed(
			Enumerable<@Nullable Object[]> localEnumerable,
			List<String> columns) {
		var currentQuery = QueryContextConfiguration.getQuery();
		if (currentQuery != null && currentQuery.isDistributedScan()) {
			ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
			var queryService = appCtx.getBean(cl.telemodem.jdbcservice2.domain.services.QueryService.class);
			boolean withMvcc = !Boolean.FALSE.equals(currentQuery.getWithMvcc());
			List<Object[]> remoteRows = queryService.fetchRemotePartitionRows(
					currentQuery.getOwner(),
					getTablename(),
					columns,
					columnSchema,
					withMvcc
			);
			Enumerable<@Nullable Object[]> combined = localEnumerable.concat(Linq4j.asEnumerable(remoteRows));
			int rowIdIdx = columns.indexOf("MVCC_ROW_ID");
			if (rowIdIdx < 0) {
				return combined;
			}
			java.util.Set<Object> seenRowIds = java.util.concurrent.ConcurrentHashMap.newKeySet();
			return combined.where(row -> {
				if (row == null || rowIdIdx >= row.length) return true;
				Object id = row[rowIdIdx];
				return id == null || seenRowIds.add(id);
			});
		}
		return localEnumerable;
	}
	
	protected abstract boolean hasValidIndex(String colName);
	private Object convertLiteral(RexLiteral literal, SqlTypeName sqlType) {
	    Object value = literal.getValue();
	    if (value instanceof org.apache.calcite.util.NlsString) {
	        return ((org.apache.calcite.util.NlsString) value).getValue();
	    } else if (value instanceof java.math.BigDecimal) {
	        BigDecimal bd = (BigDecimal) value;
	        switch (sqlType) {
	            case INTEGER: return bd.intValueExact();
	            case DECIMAL: return bd.doubleValue();
	            default: return bd;
	        }
	    } else {
	        return value; // Boolean, null, etc.
	    }
	}
	
	@Override
	public <T> Queryable<T> asQueryable(QueryProvider queryProvider, SchemaPlus schema, String tableName) {
    	long snapshotId = QueryContextConfiguration.getQuery().getSnapshotId();
    	Table table = schema.getTable(tableName);
        List<String> columns = new ArrayList<>();
        if (table instanceof ModifiableTable) {
            RelDataType rowType = table.getRowType(new JavaTypeFactoryImpl());
            rowType.getFieldList().forEach(field -> 
                columns.add(field.getName())
            );
        }
    	Enumerator<Object[]> streamingEnumerator = getStreamingEnumerator(columns,snapshotId,null);
    	Enumerable<Object[]> localEnumerable = new AbstractEnumerable<Object[]>() {
            @Override
            public Enumerator<Object[]> enumerator() {
                return streamingEnumerator;
            }
        };
    	Enumerable<Object[]> effectiveEnumerable = withRemotePartitionsIfDistributed(localEnumerable, columns);
    	return new AbstractTableQueryable<T>(queryProvider, schema, this,
		        tableName) {
		      @SuppressWarnings("unchecked")
			@Override public Enumerator<T> enumerator() {  
		    	return (Enumerator<T>) effectiveEnumerable.enumerator();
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
        if (expectedType == null) {
            throw new IllegalArgumentException("Columna no encontrada: " + columnName);
        }
        ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
        EngineService engineService = appCtx.getBean(EngineService.class);
        for (Map<String, Object> type : engineService.supportedDataTypes()) {
            Object calciteType = type.get("calciteType");
            if (calciteType != null && calciteType.toString().equals(expectedType.toString())) {
                return type;
            }
        }
        throw new IllegalArgumentException("Tipo de dato no soportado para columna: " + columnName);
    }
    
    protected Map<String, Object> convertRow(Map<String, Object> row,Map<String,Integer> newautonumbers) {
        Map<String, Object> transformed = new HashMap<>();
        for (Map.Entry<String,Object> entry : row.entrySet()) {
            String col = entry.getKey().toUpperCase();
            Object value = entry.getValue();	
            Map<String,Object> typeDef = getDataType(col);
            var columntype = columnSchema.get(col);
            if(columntype.equals(SqlTypeName.DATE) && value instanceof Long) {
            	transformed.put(col, ((Long) value).intValue());
            } else if(columntype.equals(SqlTypeName.TIMESTAMP) && value instanceof Long) {
            	transformed.put(col, value);
            } else {
            	Class<?> targetType = (Class<?>) typeDef.get("defaultJavaClass");
                GenericConverter converter = new GenericConverter(targetType);
                transformed.put(col, value == null ? null : converter.apply(String.valueOf(value)));	
            }
        }
        var keys = new ArrayList<>(autonumbers.keySet());
        for (Iterator<String> iterator = keys.iterator(); iterator.hasNext();) {
			String colauto = iterator.next();
			Integer newvalue = autonumbers.get(colauto) + 1;
			newautonumbers.put(colauto, newvalue);
			autonumbers.put(colauto, newvalue);
			transformed.put(colauto,newvalue);
		}
        return transformed;
    }
    protected boolean matches(Map<String, Object> row, Multimap<Condition.Operator, Condition> conditions) {
        for (Condition.Operator op : conditions.keySet()) {
            if (op == Condition.Operator.OR) {
                if (conditions.get(op).stream().anyMatch(c -> comparator.test(c, row))) return true;
            } else if (op == Condition.Operator.AND) {
                if (conditions.get(op).stream().allMatch(c -> comparator.test(c, row))) return true;
            }
        }
        return false;
    }
    protected void updateRow(Map<String, Object> row, Map<String, Object> newValues, List<String> updatedColumns) {
		for (String column : updatedColumns) {
			Object value = newValues.get(column);
			getDataType(column);
			row.put(column, value);
		}
	}
    
    protected EngineService getEngineService() {
        ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
        return appCtx.getBean("engineService", EngineService.class);
    }
    
    protected Map<String, Object> validateSupportedType(String dataType) {
        EngineService cservice = getEngineService();
        return cservice.supportedDataTypes().stream()
            .filter(i -> dataType.trim().equalsIgnoreCase((String) i.get("name")))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Tipo de dato no soportado: " + dataType));
    }
    



}
