package cl.telemodem.jdbcservice2.domain.types;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Set;
import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;
import com.google.common.collect.Multimap;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.BinDataProvider;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.HashMapDataProvider;
import lombok.Getter;
import lombok.extern.log4j.Log4j2;
import net.sf.jsqlparser.statement.alter.AlterExpression;
import net.sf.jsqlparser.statement.alter.AlterExpression.ColumnDataType;
import cl.telemodem.jdbcservice2.domain.core.Condition;
import cl.telemodem.jdbcservice2.domain.core.MetricsAspect;
import cl.telemodem.jdbcservice2.domain.index.Index;
import cl.telemodem.jdbcservice2.domain.index.bplustree.BPlusTree;
import cl.telemodem.jdbcservice2.domain.index.clustered.ClusteredColumnIndexLazy;
import cl.telemodem.jdbcservice2.domain.model.IndexDTO;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.application.output.DataProviderOutputPort;

@Log4j2
public class SaveableMutableTable extends MutableTable {

	private static final long serialVersionUID = 1L;
	
	@Getter
	private final List<IndexDTO> indexesList = new ArrayList<>(); 
	
	@Getter
	private transient DataProviderOutputPort provider;
	
	@Getter
	private transient Map<String,Index<String, List<Map<String,Object>>>> box = new HashMap<>();

	@Override
	public void attach(DataProviderOutputPort provider) {
		this.provider = provider;
	}
	
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void reconstructIndexes() {
		for (Iterator<IndexDTO> iterator = indexesList.iterator(); iterator.hasNext();) {
			IndexDTO entry = iterator.next();
			Index indexAlgo = null;
			if(( this.provider instanceof BinDataProvider ) || (this.provider instanceof HashMapDataProvider)) {
				indexAlgo = new BPlusTree<>();
			} else {
				indexAlgo = new ClusteredColumnIndexLazy();
			}
			indexAlgo.setName(entry.getKey());
			this.box.put(entry.getValue(), indexAlgo);
		}
	}
	
	public List<Object[]> select(List<String> columns, Long snapshot, List<Condition> cond) {
	    ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
	    var engine = appCtx.getBean("engineService", EngineService.class);
	    var metricsAspect =  appCtx.getBean("metricsAspect", MetricsAspect.class);
	    List<Map<String, Object>> visibleRows = new ArrayList<>();
	    Condition indexCondition = null;
	    String name = null;
	    for (Condition c : cond) {
	        Boolean found = false;
	    	for (Iterator<IndexDTO> iterator = indexesList.iterator(); iterator.hasNext();) {
	    		IndexDTO pair = iterator.next();
				if(pair.getValue().equals(c.getColumn())) {
					found = true;
					indexCondition = c;
					name = pair.getKey();
					break;
				}
			}
	    	if(found)
	    		break;
	    }
	    var rowPointers = indexHandler(indexCondition, name);
	    for (Map<String, Object> map : rowPointers) {
	        Integer chunkNumber = (int) map.get("chunk_number");
	        Integer offsetInChunk = (int) map.get("offset_in_chunk");
	        Integer realOffset = chunkNumber * engine.getChunkSize() + offsetInChunk;
	        
	        var row = metricsAspect.runWithMetrics(
			        () -> {
			        	return provider.getData(realOffset.longValue());
			        },
			        "cl.telemodem.jdbcservice2.application.output.DataProviderOutputPort",
			        "getData"
			);
	        validateMVCCRow(columns, snapshot, visibleRows, row);
	    }
	    List<Object[]> result = converToRetunable(columns, visibleRows);
	    return result;
	}

	private List<Map<String, Object>> indexHandler(Condition indexCondition, String indexName){
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
	    var metricsAspect =  appCtx.getBean("metricsAspect", MetricsAspect.class);
		if(indexCondition.getOperator().equals(Condition.Operator.EQ)) {
			log.info("read table {} result from index {} as equals on column {}",tablename,indexName,indexCondition.getColumn());
			return metricsAspect.runWithMetrics(() -> {
	        		return box.get(indexCondition.getColumn()).search(indexCondition.getValue().toString());
		        },
		        "cl.telemodem.jdbcservice2.domain.index.Index",
		        "search"
			);
		} else if(
	    		(indexCondition.getOperator().equals(Condition.Operator.GT)) || 
	    		(indexCondition.getOperator().equals(Condition.Operator.GTE)) 
	    		){
			List<Map<String, Object>> rowPointers = new ArrayList<>();
			log.info("read table {} result from index {} as gte on column {}",tablename,indexName,indexCondition.getColumn());
	    	var index = box.get(indexCondition.getColumn());
	    	final String icvalue = indexCondition.getValue().toString();
	    	List<List<Map<String,Object>>> ls = metricsAspect.runWithMetrics(() -> {
			        	return index.searchRange(icvalue, index.getMaxKey());
			        },
			        "cl.telemodem.jdbcservice2.domain.index.Index",
			        "searchRange"
			);
	    	for (Iterator<List<Map<String, Object>>> iterator = ls.iterator(); iterator.hasNext();) {
				List<Map<String, Object>> list = iterator.next();
				rowPointers.addAll(list);
			}
	    	return rowPointers;
		}  else if(
	    		(indexCondition.getOperator().equals(Condition.Operator.LT)) || 
	    		(indexCondition.getOperator().equals(Condition.Operator.LTE)) 
	    		){
			List<Map<String, Object>> rowPointers = new ArrayList<>();
			log.info("read table {} result from index {} as gte on column {}",tablename,indexName,indexCondition.getColumn());
	    	var index = box.get(indexCondition.getColumn());
	    	final String icvalue = indexCondition.getValue().toString();
	    	List<List<Map<String,Object>>> ls = metricsAspect.runWithMetrics(() -> {
			        	return index.searchRange(index.getMinKey(),icvalue );
			        },
			        "cl.telemodem.jdbcservice2.domain.index.Index",
			        "searchRange"
			);
	    	for (Iterator<List<Map<String, Object>>> iterator = ls.iterator(); iterator.hasNext();) {
				List<Map<String, Object>> list = iterator.next();
				rowPointers.addAll(list);
			}
	    	return rowPointers;
		}
		return null;
	}
	
	
	
	private List<Object[]> converToRetunable(List<String> columns, List<Map<String, Object>> visibleRows) {
		List<Object[]> result = new ArrayList<>();
	    for (Map<String, Object> row : visibleRows) {
	        Object[] values = new Object[columns.size()];
	        for (int i = 0; i < columns.size(); i++) {
	            values[i] = row.get(columns.get(i)); 
	        }
	        result.add(values);
	    }
		return result;
	}


	@Override
	public List<Map<String, Object>> select(List<String> columns, int offset, int chunkSize, Long snapshotId) {
	    log.info("reading page scan table {} offset {} chunkSize {}", tablename, offset, chunkSize);
	    ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
	    var metricsAspect =  appCtx.getBean("metricsAspect", MetricsAspect.class);
	    List<Map<String, Object>> visibleRows = new ArrayList<>(chunkSize);
	    int nextPhysicalOffset = offset;              // avanzamos SIEMPRE por saltos de chunk físico
	    while (visibleRows.size() < chunkSize) {
	    	
	    	final int currentOffset = nextPhysicalOffset;
	    	List<Map<String, Object>> physicalChunk = metricsAspect.runWithMetrics(
			        () -> {
			        	return provider.getData(currentOffset, chunkSize);
			        },
			        "cl.telemodem.jdbcservice2.application.output.DataProviderOutputPort",
			        "getData"
			);
	        //List<Map<String, Object>> physicalChunk = provider.getData(nextPhysicalOffset, chunkSize);
	        if (physicalChunk.isEmpty()) break;       // no hay más páginas físicas
	        for (Map<String, Object> row : physicalChunk) {
	            if (row == null) continue;
	            validateMVCCRow(columns, snapshotId, visibleRows, row);   // agrega si es visible al snapshot
	            if (visibleRows.size() >= chunkSize) break;               // ya llenamos el chunk lógico
	        }
	        nextPhysicalOffset += chunkSize;          // pedimos el SIGUIENTE chunk físico completo
	        if (physicalChunk.size() < chunkSize) {   // EOF físico: no habrá más páginas completas
	            break;
	        }
	    }
	    return visibleRows;   // tamaño == chunkSize salvo en la última página real
	}


	private void validateMVCCRow(List<String> columns, long snapshot, List<Map<String, Object>> visibleRows,
			Map<String, Object> row) {
		log.info("MVCC::{}",row);
		long validFrom = (long) row.getOrDefault("mvcc_valid_from", 0L);
		long validTo   = (long) row.getOrDefault("mvcc_valid_to", Long.MAX_VALUE);
		if (validFrom <= snapshot && snapshot < validTo) {
		    if (columns != null && !columns.isEmpty()) {
		        Map<String, Object> projected = new HashMap<>();
		        for (String col : columns) {
		            if (row.containsKey(col)) {
		                projected.put(col, row.get(col));
		            }
		        }
		        visibleRows.add(projected);
		    } else {
		        visibleRows.add(row);
		    }
		}
	}

	@Override
	public void delete(Multimap<Condition.Operator,Condition> conditions) {
	        if (conditions == null) {
	            deleteAll();
	            return;
	        }
	        Long now = System.currentTimeMillis();
	        Integer offset = 0;
	        List<Map<String, Object>> chunk = provider.getData(0, Integer.MAX_VALUE);
	        for (Map<String, Object> row : chunk) {
		         if (row != null && this.matches(row, conditions)) {
		                var newRow = new HashMap<>(row);
		                newRow.put("mvcc_valid_to", now);
		                provider.update(newRow,offset);
		                updateIndexes(List.of(offset.longValue()), List.of(newRow));
		                callTrigger("DELETE", List.of(newRow));
		         }
		         offset=offset+1;
		    }	
	}
	
	public static String generateRowId(String tableName, long timestamp) {
        try {
            String input = tableName + "|" + timestamp;
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(input.getBytes());
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("Error generating MD5 rowId", e);
        }
    }
	
	public void callTrigger(String eventName, List<Map<String, Object>> transformedRows) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var cservice =  appCtx.getBean("engineService", EngineService.class); 
		var triggerNames = this.triggers.keySet();
	    for (String triggerName : triggerNames) {
	        var triggerMap = this.triggers.get(triggerName);
	        if (triggerMap.get("EVENT").toString().equalsIgnoreCase(eventName)) {
	        	String owner = triggerMap.get("SCHEMA").toString();
	            String procName = triggerMap.get("PROCEDURE_NAME").toString();
	            @SuppressWarnings("unchecked")
	            List<String> procArgs = (List<String>) triggerMap.get("PROCEDURE_ARGS");
	            for (Map<String, Object> row : transformedRows) {
	                List<String> resolvedArgs = new ArrayList<>();
	                for (String arg : procArgs) {
	                    if (arg.startsWith("ROW.")) {
	                        String colName = arg.substring(4); // quitar "ROW."
	                        Object value = row.get(colName);
	                        if (value instanceof Number) {
	                            resolvedArgs.add(value.toString()); // números sin quotes
	                        } else if (value instanceof String) {
	                            resolvedArgs.add("'" + value.toString() + "'"); // strings con quotes
	                        } else {
	                            resolvedArgs.add("'" + String.valueOf(value) + "'"); // fallback
	                        }
	                    } else {
	                        resolvedArgs.add(arg); // si es un valor literal
	                    }
	                }
	                String sqlReal = "CALL " + procName + "(" + String.join(",", resolvedArgs) + ")";
	                cservice.raise(sqlReal, owner);
	            }
	        }
	    }
	}

	
	public void insert(List<Map<String, Object>> newRows) {
	     List<Map<String, Object>> transformedRows = new ArrayList<>();
	     for (Map<String, Object> row : newRows) {
	        	Map<String, Object> transformedRow = this.convertRow(row);
	        	String rowId = generateRowId(tablename, System.currentTimeMillis());
	        	transformedRow.put("mvcc_valid_from", new Date().getTime() );
	        	transformedRow.put("mvcc_valid_to", Long.MAX_VALUE );
	        	transformedRow.put("mvcc_row_id", rowId );
	            transformedRows.add(transformedRow);
	     }
	     List<Long> offsets = provider.addAll(transformedRows);
	     updateIndexes(offsets, transformedRows);
	     callTrigger("INSERT", transformedRows);
	}
	
	private void updateIndexes(List<Long> offsets,List<Map<String, Object>> transformedRows) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var cservice =  appCtx.getBean("engineService", EngineService.class); 
		Integer chunkSize = cservice.getChunkSize();
		for (int i = 0; i < transformedRows.size(); i++) {
	         String rowId = (String) transformedRows.get(i).get("mvcc_row_id");
	         long globalOffset = offsets.get(i);
	         int chunkNumber = (int) (globalOffset / chunkSize);
	         int offsetInChunk = (int) (globalOffset % chunkSize);
	         Map<String,Object> rowPointer = Map.of("mvcc_row_id",rowId,"chunk_number",chunkNumber,"offset_in_chunk",offsetInChunk);
	         for (Iterator<IndexDTO> iterator = indexesList.iterator(); iterator.hasNext();) {
	        	IndexDTO fieldIndexed = iterator.next();
				Object indexField = transformedRows.get(i).get(fieldIndexed.getValue());
				List<Map<String, Object>> rows = box.get(fieldIndexed.getValue()).search(indexField.toString());
				if(rows != null){
					rows.add(rowPointer);
					box.get(fieldIndexed.getValue()).insert(indexField.toString(), rows);
				} else {
					List<Map<String,Object>> newList = new ArrayList<>();
					newList.add(rowPointer);
					box.get(fieldIndexed.getValue()).insert(indexField.toString(), newList);
				}
	         }
	    }
	}
	
	@Override
	public void update(Multimap<Condition.Operator,Condition> conditions, List<Map<String, Object>> updatedDatas) {
	    Set<String> updatedColumns = updatedDatas.get(0).keySet();
	    if (conditions.isEmpty()) {
	    	updateAll(updatedDatas, updatedColumns);
	    }
	    long now = System.currentTimeMillis();
	    List<Map<String, Object>> newRows = new ArrayList<>();
	    int offset = 0;
	    List<Map<String, Object>> chunk;
	    chunk = provider.getData(0, Integer.MAX_VALUE);
	    for (Map<String, Object> row : chunk) {
	    	if (matches(row, conditions)) {
	    		var newRow1 = new HashMap<>(row);
		        var newRow = new HashMap<>(row);
		        newRow1.put("mvcc_valid_to", now);
		        provider.update(newRow1, offset);
		        newRow.put("mvcc_valid_from", now);
		        newRow.put("mvcc_valid_to", Long.MAX_VALUE);
		        updateRow(newRow, updatedDatas.get(0), new ArrayList<>(updatedColumns));
		        newRows.add(newRow);
		    }
	    	offset += 1;
	    }
	    List<Long> offsets = provider.addAll(newRows);
	    updateIndexes(offsets, newRows);
	    callTrigger("UPDATE", newRows);
	}
	

	private void updateAll(List<Map<String, Object>> updatedDatas, Set<String> updatedColumns) {
		List<Map<String, Object>> newRows = new ArrayList<>();
		long now = System.currentTimeMillis();
	    List<Map<String, Object>> chunk = provider.getData(0, Integer.MAX_VALUE);
	    Integer offset = 0;
	    for (Map<String, Object> row : chunk) {
				var newRow1 = new HashMap<>(row);
		        var newRow = new HashMap<>(row);
		        newRow1.put("mvcc_valid_to", now);
		        provider.update(newRow1, offset);
		        newRow.put("mvcc_valid_from", now);
		        newRow.put("mvcc_valid_to", Long.MAX_VALUE);
		        updateRow(newRow, updatedDatas.get(0), new ArrayList<>(updatedColumns));
		        newRows.add(newRow);
		        offset = offset + 1;
		}
	    List<Long> offsets = provider.addAll(newRows);
	    updateIndexes(offsets, newRows);
	    callTrigger("UPDATE", newRows);
	}

	
	@Override
	public void deleteAll() {
	    long now = System.currentTimeMillis();
	    List<Map<String, Object>> chunk = provider.getData(0, Integer.MAX_VALUE);
	    Integer offset = 0;
	    for (Map<String, Object> row : chunk) {
	    	if (row != null) {
	    		row.put("mvcc_valid_to", now);
		        provider.update(row, offset);
		        updateIndexes(List.of(offset.longValue()), List.of(row));
		        callTrigger("DELETE", List.of(row));
		    }
	    	offset += 1;
	    }
	}

	@Override
	public Map<String, SqlTypeName> getTypes() {
		return new HashMap<>(columnSchema);
	}

	@Override
	public void alterAdd(AlterExpression expr) {
	    for (ColumnDataType colType : expr.getColDataTypeList()) {
	            String columna = colType.getColumnName().toUpperCase();
	            String colDataTypeStr = colType.getColDataType().toString();
	            int parenIndex = colDataTypeStr.indexOf("(");
	            String dataType = (parenIndex != -1) ? colDataTypeStr.substring(0, parenIndex) : colDataTypeStr;
	            Map<String, Object> datatype = validateSupportedType(dataType);
	            if (columnSchema.containsKey(columna)) {
	                throw new IllegalArgumentException("La columna '" + columna + "' ya existe en la tabla.");
	            }
	            columnSchema.put(columna, SqlTypeName.lookup(datatype.get("calciteType").toString()));
	            addColumnToRows(columna);
	    }
	}


	private void addColumnToRows(String columnName) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
	    var engine =  appCtx.getBean("engineService", EngineService.class);
	    int offset = 0;
	    int chunkSize = engine.getChunkSize();
	    List<Map<String, Object>> chunk;
		do {
        	chunk = provider.getData(offset, chunkSize);
        	for (Map<String, Object> row : chunk) {
    	        row.put(columnName, null);
    	    }
        	offset += chunk.size();
        } while (!chunk.isEmpty());
	}

	@Override
	public void alterRemove(AlterExpression expr) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var engine =  appCtx.getBean("engineService", EngineService.class);
		int offset = 0;
		int chunkSize = engine.getChunkSize();
		String columna = expr.getColumnName().toUpperCase();
		List<Map<String, Object>> chunk;
		do {
	        chunk = provider.getData(offset, chunkSize);
	        columnSchema.remove(columna);
			for (Map<String, Object> row : chunk) {
				row.remove(columna);
			}
			offset += chunk.size();
	    } while (!chunk.isEmpty());
	}

	@Override
	public void setComments(String comments) {
		// TODO Auto-generated method stub
	}

	@Override
	public void unattach() {
		provider.close();
	}

	@Override
	public void compact() {
		provider.compact();
	}

	@Override
	public boolean hasValidIndex(String colName) {
		Boolean isValid = false;
		for (Iterator<IndexDTO> iterator = indexesList.iterator(); iterator.hasNext();) {
			IndexDTO pair = iterator.next();
			if(pair.getValue().equals(colName)) {
				isValid = true;
				break;
			}
		}
		return isValid;
	}

	@Override
	public String getTableType() {
		return "TABLE";
	}

}
