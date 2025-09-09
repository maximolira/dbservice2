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
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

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
import cl.telemodem.jdbcservice2.domain.core.QueryContextConfiguration;
import cl.telemodem.jdbcservice2.domain.index.Index;
import cl.telemodem.jdbcservice2.domain.index.bplustree.BPlusTree;
import cl.telemodem.jdbcservice2.domain.index.clustered.ClusteredColumnIndexLazy;
import cl.telemodem.jdbcservice2.domain.model.IndexDTO;
import cl.telemodem.jdbcservice2.domain.model.ProviderInfoDTO;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.application.output.DataProviderOutputPort;

@Log4j2
public class SaveableMutableTable extends MutableTable {

	private static final long serialVersionUID = 1L;
	
	@Getter
	private final List<IndexDTO> indexesList = new CopyOnWriteArrayList<>(); 
	
	@Getter
	private transient List<DataProviderOutputPort> providers = new CopyOnWriteArrayList<>();
	
	@Getter
	private transient Map<String,Index<String, List<Map<String,Object>>>> box = new ConcurrentHashMap<>();

	@Override
	public void attach(DataProviderOutputPort provider) {
		this.providers.add(provider);
	}
	
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void reconstructIndexes() {
		for (Iterator<IndexDTO> iterator = indexesList.iterator(); iterator.hasNext();) {
			IndexDTO entry = iterator.next();
			Index indexAlgo = null;
			if(( this.providers.get(0) instanceof BinDataProvider ) || (this.providers.get(0) instanceof HashMapDataProvider)) {
				indexAlgo = new BPlusTree<>();
			} else {
				indexAlgo = new ClusteredColumnIndexLazy();
			}
			indexAlgo.setName(entry.getKey());
			Long snapshotId = new Date().getTime();
			var keys = new ArrayList<>(columnSchema.keySet());
			
			for (DataProviderOutputPort provider : providers) {
				List<ProviderInfoDTO> chunk = provider.getData(0, Integer.MAX_VALUE);
				for (ProviderInfoDTO info : chunk) {
					Map<String, Object> row = info.getValue();
			    	List<Map<String, Object>> visibleRows = new ArrayList<>();
			    	List<String> rowids = validateMVCCRow(keys, snapshotId, visibleRows, row, QueryContextConfiguration.getQuery().getWithMvcc());
			    	String rowId = rowids.get(0);
			    	if(!visibleRows.isEmpty()) {
			    		Map<String,Object> rowPointer = Map.of(
				                "mvcc_row_id", rowId,
				                "offset", info.getKey(),
				                "partition",provider.getPartitionId()
				        );
			    		String key = row.get(entry.getValue()).toString();
			            List<Map<String,Object>> existingList = (List<Map<String,Object>>)indexAlgo.search(key);
			            List<Map<String,Object>> newList;
			            newList = (existingList == null)?new ArrayList<>():new ArrayList<>(existingList); 
			            newList.add(rowPointer);
			            indexAlgo.insert(key, newList);	
			    	}
			    }
			}
			this.box.put(entry.getValue(), indexAlgo);
		}
	}
	
	@SuppressWarnings({ "rawtypes", "unchecked" })
	public void addIndex(IndexDTO entry,Index indexAlgo) {
	    indexAlgo.setName(entry.getKey());
	    indexAlgo = calculateIndex(entry, indexAlgo);
	    this.box.put(entry.getValue(), indexAlgo);
	}
	private Index<String, List<Map<String,Object>>> calculateIndex(IndexDTO entry, Index<String, List<Map<String,Object>>> indexAlgo) {
	    Long snapshotId = new Date().getTime();
	    var keys = new ArrayList<>(columnSchema.keySet());
	    for (DataProviderOutputPort provider : providers) {
		    List<ProviderInfoDTO> chunk = provider.getData(0, Integer.MAX_VALUE);
		    for (ProviderInfoDTO info : chunk) {
		    	Map<String, Object> row = info.getValue();
		        List<Map<String, Object>> visibleRows = new ArrayList<>();
		        List<String> rowids = validateMVCCRow(keys, snapshotId, visibleRows, row,QueryContextConfiguration.getQuery().getWithMvcc());
		        if (!visibleRows.isEmpty()) {
		            String rowId = rowids.get(0);
		            Map<String,Object> rowPointer = Map.of(
		                "mvcc_row_id", rowId,
		                "offset", info.getKey(),
		                "partition",provider.getPartitionId()
		            );
		            String key = row.get(entry.getValue()).toString();
		            List<Map<String,Object>> existingList = indexAlgo.search(key);
		            List<Map<String,Object>> newList;
		            newList = (existingList == null)?new ArrayList<>():new ArrayList<>(existingList); 
		            newList.add(rowPointer);
		            indexAlgo.insert(key, newList);
		        }
		    }
	    }
	    return indexAlgo;
	}


	
	public List<Object[]> select(List<String> columns, Long snapshot, List<Condition> cond) {
	    ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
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
	        Long realOffset = (Long) map.get("offset");
	        Integer partition = (Integer) map.get("partition");
	        var row = metricsAspect.runWithMetrics(
			        () -> {
			        	for (Iterator<DataProviderOutputPort> iterator = providers.iterator(); iterator.hasNext();) {
							var provider = iterator.next();
							if(provider.getPartitionId().equals(partition)) {
								return provider.getData(realOffset);		
							} 
						}
			        	return null;
			        },
			        "cl.telemodem.jdbcservice2.application.output.DataProviderOutputPort",
			        "getData"
			);
	        validateMVCCRow(columns, snapshot, visibleRows, row,QueryContextConfiguration.getQuery().getWithMvcc());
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
	    	List<ProviderInfoDTO> physicalChunk = metricsAspect.runWithMetrics(
			        () -> {
			        	List<ProviderInfoDTO> allPhysicalChunk = new ArrayList<>();
			        	for (Iterator<DataProviderOutputPort> iterator = providers.iterator(); iterator.hasNext();) {
							var provider = iterator.next();
							allPhysicalChunk.addAll(provider.getData(currentOffset, chunkSize));
			        	}
			        	return allPhysicalChunk; 
			        },
			        "cl.telemodem.jdbcservice2.application.output.DataProviderOutputPort",
			        "getData"
			);
	        //List<Map<String, Object>> physicalChunk = provider.getData(nextPhysicalOffset, chunkSize);
	        if (physicalChunk.isEmpty()) break;       // no hay más páginas físicas
	        for (ProviderInfoDTO info : physicalChunk) {
				Map<String, Object> row = info.getValue();
	            if (row == null) continue;
	            validateMVCCRow(columns, snapshotId, visibleRows, row,QueryContextConfiguration.getQuery().getWithMvcc());   
	            if (visibleRows.size() >= chunkSize) break;
	        }
	        nextPhysicalOffset += chunkSize;          // pedimos el SIGUIENTE chunk físico completo
	        if (physicalChunk.size() < chunkSize) {   // EOF físico: no habrá más páginas completas
	            break;
	        }
	    }
	    return visibleRows;   // tamaño == chunkSize salvo en la última página real
	}


	private List<String> validateMVCCRow(List<String> columns, long snapshot, List<Map<String, Object>> visibleRows,
			Map<String, Object> row,Boolean isActiveMVCC) {
		
		if(isActiveMVCC) {
			log.info("MVCC::{}",row);
			List<String> rowIds = new ArrayList<>();
			long validFrom = (long) row.getOrDefault("MVCC_VALID_FROM", 0L);
			long validTo   = (long) row.getOrDefault("MVCC_VALID_TO", Long.MAX_VALUE);
			if (validFrom <= snapshot && snapshot < validTo) {
				rowIds.add(row.get("MVCC_ROW_ID").toString());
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
			return rowIds;	
		} else {
			List<String> rowIds = new ArrayList<>();
			rowIds.add(row.get("MVCC_ROW_ID").toString());
			visibleRows.add(row);
			return rowIds;
		}
		
		
		
		
		
	}

	@Override
	public void delete(Multimap<Condition.Operator,Condition> conditions) {
	        if (conditions == null) {
	            deleteAll();
	            return;
	        }
	        Long now = System.currentTimeMillis();
	        for (Iterator<DataProviderOutputPort> iterator = providers.iterator(); iterator.hasNext();) {
				var provider = iterator.next();
		        List<ProviderInfoDTO> chunk = provider.getData(0, Integer.MAX_VALUE);
		        for (ProviderInfoDTO info : chunk) {
					Map<String, Object> row = info.getValue();
			         if (row != null && this.matches(row, conditions)) {
			                var newRow = new HashMap<>(row);
			                newRow.put("MVCC_VALID_TO", now);
			                provider.update(newRow,info.getKey());
			                updateIndexes(List.of(info.getKey()), List.of(newRow),provider.getPartitionId());
			                callTrigger("DELETE", List.of(newRow));
			         }
			    }
	        }
	}
	
	public static String generateRowId(String tableName, String queryId) {
        try {
            String input = tableName + "|" + queryId;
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

	private Integer getPartition(String rowId, int numPartitions) {
	    int hash = rowId.hashCode();
	    hash = hash & 0x7FFFFFFF;
	    return hash % numPartitions;
	}
	
	public void insert(List<Map<String, Object>> newRows) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var engine =  appCtx.getBean("engineService", EngineService.class); 
		Map<Integer,List<Map<String, Object>>> transformedRows = new HashMap<>();
	    for (Map<String, Object> row : newRows) {
	        	Map<String, Object> transformedRow = this.convertRow(row);
	        	String queryId = QueryContextConfiguration.getQuery().getQueryId();
	        	String rowId = generateRowId(tablename, queryId);
	        	
	        	if(box.get("MVCC_ROW_ID").search(rowId) != null) {
	        		continue;
	        	}    	
	        	Integer partition = getPartition(rowId, engine.getPartitions());
	        	transformedRow.put("MVCC_VALID_FROM", new Date().getTime() );
	        	transformedRow.put("MVCC_VALID_TO", Long.MAX_VALUE );
	        	transformedRow.put("MVCC_ROW_ID", rowId );
	        	transformedRow.put("PARTITION", partition );
	        	if(transformedRows.containsKey(partition)) {
	        		transformedRows.get(partition).add(transformedRow);
	        	} else {
	        		List<Map<String, Object>> newL = new ArrayList<>();
	        		newL.add(transformedRow);
	        		transformedRows.put(partition, newL);
	        	}
	    }
	    List<Integer> particiones = new ArrayList<>(transformedRows.keySet());
	    
	    for (Iterator<Integer> iterator = particiones.iterator(); iterator.hasNext();) {
			Integer particionId = iterator.next();
		    for (Iterator<DataProviderOutputPort> iterator2 = providers.iterator(); iterator2.hasNext();) {
				DataProviderOutputPort provider = iterator2.next();
				if(provider.getPartitionId().equals(particionId) && particionId.equals(QueryContextConfiguration.getQuery().getPartition())) {
					List<Long> offsets = provider.addAll(transformedRows.get(particionId));
				    updateIndexes(offsets, transformedRows.get(particionId),provider.getPartitionId());
				    callTrigger("INSERT", transformedRows.get(particionId));	
				}		
			}
			
		}
	}
	
	private void updateIndexes(List<Long> offsets,List<Map<String, Object>> transformedRows,Integer partition) {
		for (int i = 0; i < transformedRows.size(); i++) {
	         String rowId = (String) transformedRows.get(i).get("MVCC_ROW_ID");
	         long globalOffset = offsets.get(i);
	         Map<String,Object> rowPointer = Map.of("mvcc_row_id",rowId,"offset",globalOffset,"partition",partition);
	         for (Iterator<IndexDTO> iterator = indexesList.iterator(); iterator.hasNext();) {
	        	IndexDTO fieldIndexed = iterator.next();
				Object indexField = transformedRows.get(i).get(fieldIndexed.getValue());
				List<Map<String, Object>> rows = box.get(fieldIndexed.getValue()).search(indexField.toString());
				if(rows != null){
					List<Map<String,Object>> newList = new ArrayList<>(rows);
					newList.add(rowPointer);
					rows.add(rowPointer);
					box.get(fieldIndexed.getValue()).insert(indexField.toString(), newList);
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
	    
	    for (Iterator<DataProviderOutputPort> iterator = providers.iterator(); iterator.hasNext();) {
			var provider = iterator.next();
		    List<ProviderInfoDTO> chunk = provider.getData(0, Integer.MAX_VALUE);
	        for (ProviderInfoDTO info : chunk) {
				Map<String, Object> row = info.getValue();
		    	if (matches(row, conditions)) {
		    		var newRow1 = new HashMap<>(row);
			        var newRow = new HashMap<>(row);
			        newRow1.put("MVCC_VALID_TO", now);
			        provider.update(newRow1, info.getKey());
			        newRow.put("MVCC_VALID_FROM", now);
			        newRow.put("MVCC_VALID_TO", Long.MAX_VALUE);
			        updateRow(newRow, updatedDatas.get(0), new ArrayList<>(updatedColumns));
			        newRows.add(newRow);
			    }
		    }
		    List<Long> offsets = provider.addAll(newRows);
		    updateIndexes(offsets, newRows,provider.getPartitionId());
		    callTrigger("UPDATE", newRows);
	    }
	}
	

	private void updateAll(List<Map<String, Object>> updatedDatas, Set<String> updatedColumns) {
		List<Map<String, Object>> newRows = new ArrayList<>();
		long now = System.currentTimeMillis();
		
		for (Iterator<DataProviderOutputPort> iterator = providers.iterator(); iterator.hasNext();) {
			var provider = iterator.next();
			List<ProviderInfoDTO> chunk = provider.getData(0, Integer.MAX_VALUE);
	        for (ProviderInfoDTO info : chunk) {
				Map<String, Object> row = info.getValue();
				var newRow1 = new HashMap<>(row);
			    var newRow = new HashMap<>(row);
			    newRow1.put("MVCC_VALID_TO", now);
			    provider.update(newRow1, info.getKey());
			    newRow.put("MVCC_VALID_FROM", now);
			    newRow.put("MVCC_VALID_TO", Long.MAX_VALUE);
			    updateRow(newRow, updatedDatas.get(0), new ArrayList<>(updatedColumns));
			    newRows.add(newRow);
			}
		    List<Long> offsets = provider.addAll(newRows);
		    updateIndexes(offsets, newRows,provider.getPartitionId());
		    callTrigger("UPDATE", newRows);
		}
	}

	
	@Override
	public void deleteAll() {
	    long now = System.currentTimeMillis();
	    for (Iterator<DataProviderOutputPort> iterator = providers.iterator(); iterator.hasNext();) {
			var provider = iterator.next();
		    List<ProviderInfoDTO> chunk = provider.getData(0, Integer.MAX_VALUE);
	        for (ProviderInfoDTO info : chunk) {
				Map<String, Object> row = info.getValue();
		    	if (row != null) {
		    		row.put("MVCC_VALID_TO", now);
			        provider.update(row, info.getKey());
			        updateIndexes(List.of(info.getKey()), List.of(row),provider.getPartitionId());
			        callTrigger("DELETE", List.of(row));
			    }
		    }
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
		for (Iterator<DataProviderOutputPort> iterator = providers.iterator(); iterator.hasNext();) {
			var provider = iterator.next();
		    List<ProviderInfoDTO> chunk = provider.getData(0, Integer.MAX_VALUE);
		    for (ProviderInfoDTO info : chunk) {
				Map<String, Object> row = info.getValue();
	    	    row.put(columnName, null);
	    	}
		}
	}

	@Override
	public void alterRemove(AlterExpression expr) {
		String columna = expr.getColumnName().toUpperCase();
		for (Iterator<DataProviderOutputPort> iterator = providers.iterator(); iterator.hasNext();) {
			var provider = iterator.next();
			List<ProviderInfoDTO> chunk = provider.getData(0, Integer.MAX_VALUE);
			columnSchema.remove(columna);
		    for (ProviderInfoDTO info : chunk) {
				Map<String, Object> row = info.getValue();
				row.remove(columna);
		    }
		}
	}

	@Override
	public void setComments(String comments) {
		// TODO Auto-generated method stub
	}

	@Override
	public void unattach() {
		for (Iterator<DataProviderOutputPort> iterator = providers.iterator(); iterator.hasNext();) {
			var provider = iterator.next();
			provider.close();
		}
	}

	@Override
	public void compact() {
		for (Iterator<DataProviderOutputPort> iterator = providers.iterator(); iterator.hasNext();) {
			var provider = iterator.next();
			provider.compact();
		}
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
