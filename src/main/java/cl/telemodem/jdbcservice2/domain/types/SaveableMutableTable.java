package cl.telemodem.jdbcservice2.domain.types;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Set;
import java.util.TimeZone;
import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;
import com.google.common.collect.Multimap;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.BinDataProvider;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.ColumnarDataProvider;
import cl.telemodem.jdbcservice2.infraestructure.output.providers.HashMapDataProvider;
import lombok.Getter;
import lombok.Setter;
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
import cl.telemodem.jdbcservice2.domain.mpp.ClusterRouter;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.application.output.DataProviderOutputPort;

@Log4j2
public class SaveableMutableTable extends MutableTable {

	private static final long serialVersionUID = 1L;
	
	@Getter
	private final List<IndexDTO> indexesList = new ArrayList<>();

	@Getter
	@Setter
	private Long binSnapshotLength;

	@Getter
	@Setter
	private String storageType;
	
	@Getter
	private transient DataProviderOutputPort provider;
	
	@Getter
	private transient Map<String,Index<String, List<Map<String,Object>>>> box = new HashMap<>();

	
	
	@Override
	public void attach(DataProviderOutputPort provider) {
		this.provider = provider;
		if (provider instanceof BinDataProvider) {
			this.storageType = "BIN";
		} else if (provider instanceof ColumnarDataProvider) {
			this.storageType = "COLUMNS";
		} else if (provider instanceof HashMapDataProvider) {
			this.storageType = "HASHMAP";
		}
	}
	
	@SuppressWarnings({ "rawtypes" })
	public void reconstructIndexes() {
		if (this.box == null) {
			this.box = new HashMap<>();
		}
		for (Iterator<IndexDTO> iterator = indexesList.iterator(); iterator.hasNext();) {
			IndexDTO indexdto = iterator.next();
			log.info("reconstruyendo indice {} de la columna {} en tabla {}",indexdto.getKey(),indexdto.getValue(),getTablename());
			Index indexAlgo = null;
			if(( this.provider instanceof BinDataProvider ) || (this.provider instanceof HashMapDataProvider)) {
				indexAlgo = new BPlusTree<>();
			} else {
				indexAlgo = new ClusteredColumnIndexLazy();
			}
			var dtype = getColumnSchema().get(indexdto.getValue().trim().toUpperCase());
			indexAlgo.setDatatype(dtype);
			addIndex(indexdto,indexAlgo);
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
	    
	    List<ProviderInfoDTO> chunk = provider.getData(0, Integer.MAX_VALUE);
	    for (ProviderInfoDTO info : chunk) {
	    	Map<String, Object> row = info.getValue();
	        List<Map<String, Object>> visibleRows = new ArrayList<>();
	        List<String> rowids = validateMVCCRow(keys, snapshotId, visibleRows, row);
	        if (!visibleRows.isEmpty()) {
	            String rowId = rowids.get(0);
	            Map<String,Object> rowPointer = Map.of(
	                "mvcc_row_id", rowId,
	                "offset", info.getKey()
	            );
	            String key = row.get(entry.getValue()).toString();
	            List<Map<String,Object>> existingList = indexAlgo.search(key);
	            List<Map<String,Object>> newList;
	            newList = (existingList == null)?new ArrayList<>():new ArrayList<>(existingList); 
	            newList.add(rowPointer);
	            indexAlgo.insert(key, newList);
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
	    if (rowPointers != null) {
	        for (Map<String, Object> map : rowPointers) {
	            Long realOffset = (Long) map.get("offset");
	            
	            var row = metricsAspect.runWithMetrics(
				        () -> {
				        	return provider.getData(realOffset);
				        },
				        "cl.telemodem.jdbcservice2.application.output.DataProviderOutputPort",
				        "getData"
				);
	            if (row != null) {
	                validateMVCCRow(columns, snapshot, visibleRows, row);
	            }
	        }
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
				if(indexCondition.getValue() instanceof GregorianCalendar) {
					GregorianCalendar cal = (GregorianCalendar) indexCondition.getValue();
				    cal.setTimeZone(TimeZone.getTimeZone("UTC"));
				    var index = box.get(indexCondition.getColumn());
				    if(index.getDatatype().equals(SqlTypeName.DATE)) {
				    	Long days = cal.toZonedDateTime()
				                .toLocalDate()
				                .toEpochDay();				
				    	Integer daysEpoch = days.intValue();
				    	return box.get(indexCondition.getColumn()).search(daysEpoch.toString());	
				    } else {
				    	Long millis = cal.toZonedDateTime()
				                 .toInstant()
				                 .toEpochMilli();				
				    	return box.get(indexCondition.getColumn()).search(millis.toString());
				    }
				} else {
					return box.get(indexCondition.getColumn()).search(indexCondition.getValue().toString());
				}
				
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
			        	return provider.getData(currentOffset, chunkSize);
			        },
			        "cl.telemodem.jdbcservice2.application.output.DataProviderOutputPort",
			        "getData"
			);
	        //List<Map<String, Object>> physicalChunk = provider.getData(nextPhysicalOffset, chunkSize);
	        if (physicalChunk.isEmpty()) break;       // no hay más páginas físicas
	        for (ProviderInfoDTO info : physicalChunk) {
				Map<String, Object> row = info.getValue();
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


	private List<String> validateMVCCRow(List<String> columns, long snapshot, List<Map<String, Object>> visibleRows,
			Map<String, Object> row) {
		if (row == null) {
			return List.of();
		}
		Boolean isActiveMVCC = QueryContextConfiguration.getQuery().getWithMvcc();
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
	public Integer delete(Multimap<Condition.Operator,Condition> conditions) {
	        if (conditions == null) {
	            deleteAll();
	            return 0;
	        }
	        Long now = System.currentTimeMillis();
	        
	        List<ProviderInfoDTO> chunk = provider.getData(0, Integer.MAX_VALUE);
	        Integer affected = 0;
	        for (ProviderInfoDTO info : chunk) {
				Map<String, Object> row = info.getValue();
		         if (row != null && this.matches(row, conditions)) {
		        	 	
		                var newRow = new HashMap<>(row);
		                newRow.put("MVCC_VALID_TO", now);
		                provider.update(newRow,info.getKey());
		                updateIndexes(List.of(info.getKey()), List.of(newRow));
		                callTrigger("DELETE", List.of(newRow));
		                affected ++;
		         }
		    }
	        return affected;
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

	
	public Map<String,Integer> insert(List<Map<String, Object>> newRows) {
		 String sourceQueId = QueryContextConfiguration.getQuery().getQueryId();
	     List<Map<String, Object>> transformedRows = new ArrayList<>();
	     ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		 var engine =  appCtx.getBean("engineService", EngineService.class); 
		 var clusterRouter = appCtx.getBean("configClusterRouter", ClusterRouter.class);
		 List<String> assignedPartitions = engine.getAssignedPartitions();
	     Map<String,Integer> newautonumbers = new HashMap<>();
		 String upiCol = findUniquePrimaryIndexColumn();
		 Set<String> batchUpiValues = new java.util.HashSet<>();
		 long now = System.currentTimeMillis();
		 for (Map<String, Object> row : newRows) {
	        	
	        		Map<String, Object> transformedRow = this.convertRow(row,newautonumbers);
		        	String queryId = QueryContextConfiguration.getQuery().getQueryId();
		        	String rowId = generateRowId(tablename, queryId);
		        	if(box.get("MVCC_ROW_ID").search(rowId) != null) {
		        		continue;
		        	}
		        	if (upiCol != null) {
		        		validateUniquePrimaryIndexForInsert(upiCol, transformedRow, batchUpiValues, now);
		        	}
		        	transformedRow.put("MVCC_VALID_FROM", now );
		        	transformedRow.put("MVCC_VALID_TO", Long.MAX_VALUE );
		        	transformedRow.put("MVCC_ROW_ID", rowId );
		        	transformedRow.put("MVCC_SOURCE", sourceQueId );
		        	String routingKey = (upiCol != null && transformedRow.get(upiCol) != null)
		        			? (tablename + ":" + transformedRow.get(upiCol).toString())
		        			: rowId;
		        	String targetNodeClusterID = clusterRouter.resolveTargetNode(routingKey);
		        	transformedRow.put("MPP_PARTITION",targetNodeClusterID );
		        	if (assignedPartitions.contains(targetNodeClusterID)) {
			                transformedRows.add(transformedRow);
			        }
	
				
			 		        	
	     }
	     
	     List<Long> offsets = provider.addAll(transformedRows);
	     updateIndexes(offsets, transformedRows);
	     callTrigger("INSERT", transformedRows);
	     return newautonumbers;
	}
	
	private void updateIndexes(List<Long> offsets, List<Map<String, Object>> transformedRows) {
	    for (int i = 0; i < transformedRows.size(); i++) {
	        String rowId = (String) transformedRows.get(i).get("MVCC_ROW_ID");
	        long newOffset = offsets.get(i);

	        // Puntero actualizado
	        Map<String,Object> rowPointer = Map.of(
	            "mvcc_row_id", rowId,
	            "offset", newOffset
	        );

	        // Actualizar todos los índices de esta fila
	        for (IndexDTO fieldIndexed : indexesList) {
	            Object indexField = transformedRows.get(i).get(fieldIndexed.getValue());
	            if (indexField == null) continue;

	            List<Map<String, Object>> rows = box.get(fieldIndexed.getValue()).search(indexField.toString());
	            if (rows != null) {
	                // Reemplazar si ya existe el mismo rowId
	                rows.removeIf(r -> rowId.equals(r.get("mvcc_row_id")));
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
	public Integer update(Multimap<Condition.Operator,Condition> conditions, List<Map<String, Object>> updatedDatas) {
	    Set<String> updatedColumns = updatedDatas.get(0).keySet();
	    if (conditions.isEmpty()) {
	    	updateAll(updatedDatas, updatedColumns);
	    	return 0;
	    }
	    long now = System.currentTimeMillis();
	    List<Map<String, Object>> newRows = new ArrayList<>();
	    String sourceQueId = QueryContextConfiguration.getQuery().getQueryId();
	    List<ProviderInfoDTO> chunk = provider.getData(0, Integer.MAX_VALUE);
	    String upiCol = findUniquePrimaryIndexColumn();
	    List<ProviderInfoDTO> matched = new ArrayList<>();
        for (ProviderInfoDTO info : chunk) {
			Map<String, Object> row = info.getValue();
	    	if (row != null && matches(row, conditions)) {
	    		matched.add(info);
		    }
	    }
        if (upiCol != null && updatedColumns.contains(upiCol) && !matched.isEmpty()) {
        	Set<String> matchedRowIds = new java.util.HashSet<>();
        	for (ProviderInfoDTO info : matched) {
        		Object rid = info.getValue().get("MVCC_ROW_ID");
        		if (rid != null) matchedRowIds.add(rid.toString());
        	}
        	validateUniquePrimaryIndexForUpdate(upiCol, updatedDatas.get(0).get(upiCol), matchedRowIds, now);
        }
        for (ProviderInfoDTO info : matched) {
			Map<String, Object> row = info.getValue();
    		var newRow1 = new HashMap<>(row);
	        var newRow = new HashMap<>(row);
	        newRow1.put("MVCC_VALID_TO", now);
	        provider.update(newRow1, info.getKey());
	        newRow.put("MVCC_VALID_FROM", now);
	        newRow.put("MVCC_VALID_TO", Long.MAX_VALUE);
	        newRow.put("MVCC_SOURCE", sourceQueId );
	        updateRow(newRow, updatedDatas.get(0), new ArrayList<>(updatedColumns));
	        newRows.add(newRow);
	    }
	    List<Long> offsets = provider.addAll(newRows);
	    updateIndexes(offsets, newRows);
	    callTrigger("UPDATE", newRows);
	    return offsets.size();
	}
	
	public void rollback(List<String> queryIds) {
		if (queryIds == null || queryIds.isEmpty()) {
			return;
		}
		for (Iterator<String> iterator = queryIds.iterator(); iterator.hasNext();) {
			String queryIdstr = iterator.next();
			var finded = this.box.get("MVCC_SOURCE").search(queryIdstr);
			if(finded != null) {
				for (Iterator<Map<String, Object>> iterator2 = finded.iterator(); iterator2.hasNext();) {
					Map<String, Object> map = iterator2.next();
					provider.rollback((Long)map.get("offset"));
				}
			}
		}
		
	}

	private void updateAll(List<Map<String, Object>> updatedDatas, Set<String> updatedColumns) {
		List<Map<String, Object>> newRows = new ArrayList<>();
		long now = System.currentTimeMillis();
		String sourceQueId = QueryContextConfiguration.getQuery().getQueryId();
		List<ProviderInfoDTO> chunk = provider.getData(0, Integer.MAX_VALUE);
		String upiCol = findUniquePrimaryIndexColumn();
		if (upiCol != null && updatedColumns.contains(upiCol) && !chunk.isEmpty()) {
			Set<String> matchedRowIds = new java.util.HashSet<>();
			for (ProviderInfoDTO info : chunk) {
				Map<String, Object> row = info.getValue();
				if (row != null && !Boolean.TRUE.equals(row.get("__DELETED__"))) {
					long vf = ((Number) row.getOrDefault("MVCC_VALID_FROM", 0L)).longValue();
					long vt = ((Number) row.getOrDefault("MVCC_VALID_TO", Long.MAX_VALUE)).longValue();
					if (vf <= now && now < vt && row.get("MVCC_ROW_ID") != null) {
						matchedRowIds.add(row.get("MVCC_ROW_ID").toString());
					}
				}
			}
			if (!matchedRowIds.isEmpty()) {
				validateUniquePrimaryIndexForUpdate(upiCol, updatedDatas.get(0).get(upiCol), matchedRowIds, now);
			}
		}
        for (ProviderInfoDTO info : chunk) {
			Map<String, Object> row = info.getValue();
			var newRow1 = new HashMap<>(row);
		    var newRow = new HashMap<>(row);
		    newRow1.put("MVCC_VALID_TO", now);
		    provider.update(newRow1, info.getKey());
		    newRow.put("MVCC_VALID_FROM", now);
		    newRow.put("MVCC_VALID_TO", Long.MAX_VALUE);
		    newRow.put("MVCC_SOURCE", sourceQueId );
		    updateRow(newRow, updatedDatas.get(0), new ArrayList<>(updatedColumns));
		    newRows.add(newRow);
		}
	    List<Long> offsets = provider.addAll(newRows);
	    updateIndexes(offsets, newRows);
	    callTrigger("UPDATE", newRows);
	}

	
	@Override
	public void deleteAll() {
	    long now = System.currentTimeMillis();
	    List<ProviderInfoDTO> chunk = provider.getData(0, Integer.MAX_VALUE);
        for (ProviderInfoDTO info : chunk) {
			Map<String, Object> row = info.getValue();
	    	if (row != null) {
	    		row.put("MVCC_VALID_TO", now);
		        provider.update(row, info.getKey());
		        updateIndexes(List.of(info.getKey()), List.of(row));
		        callTrigger("DELETE", List.of(row));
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
	    List<ProviderInfoDTO> chunk = provider.getData(0, Integer.MAX_VALUE);
	    for (ProviderInfoDTO info : chunk) {
			Map<String, Object> row = info.getValue();
    	    row.put(columnName, null);
    	}
	}

	@Override
	public void alterRemove(AlterExpression expr) {
		String columna = expr.getColumnName().toUpperCase();
		List<ProviderInfoDTO> chunk = provider.getData(0, Integer.MAX_VALUE);
		columnSchema.remove(columna);
	    for (ProviderInfoDTO info : chunk) {
			Map<String, Object> row = info.getValue();
			row.remove(columna);
	    }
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

	private String findUniquePrimaryIndexColumn() {
		for (IndexDTO idx : indexesList) {
			if ("UPI".equalsIgnoreCase(idx.getKey())) {
				return idx.getValue();
			}
		}
		return null;
	}

	private void validateUniquePrimaryIndexForInsert(String upiCol, Map<String, Object> transformedRow,
			Set<String> batchUpiValues, long now) {
		Object val = transformedRow.get(upiCol);
		if (val == null) {
			throw new IllegalArgumentException("UPI column '" + upiCol + "' cannot be null in table " + tablename);
		}
		String keyStr = val.toString();
		if (!batchUpiValues.add(keyStr)) {
			throw new IllegalArgumentException(
					"Duplicate value '" + keyStr + "' for unique primary index (UPI) '" + upiCol + "' in table " + tablename);
		}
		if (hasLiveRowWithKey(upiCol, keyStr, null, now)) {
			throw new IllegalArgumentException(
					"Duplicate value '" + keyStr + "' for unique primary index (UPI) '" + upiCol + "' in table " + tablename);
		}
	}

	private void validateUniquePrimaryIndexForUpdate(String upiCol, Object newValue, Set<String> excludedRowIds, long now) {
		if (newValue == null) {
			throw new IllegalArgumentException("UPI column '" + upiCol + "' cannot be null in table " + tablename);
		}
		if (excludedRowIds.size() > 1) {
			throw new IllegalArgumentException(
					"Cannot update multiple rows to the same UPI value '" + newValue + "' in table " + tablename);
		}
		if (hasLiveRowWithKey(upiCol, newValue.toString(), excludedRowIds, now)) {
			throw new IllegalArgumentException(
					"Duplicate value '" + newValue + "' for unique primary index (UPI) '" + upiCol + "' in table " + tablename);
		}
	}

	private boolean hasLiveRowWithKey(String col, String keyStr, Set<String> excludedRowIds, long now) {
		var index = box.get(col);
		if (index == null) {
			return false;
		}
		List<Map<String, Object>> pointers = index.search(keyStr);
		if (pointers == null) {
			return false;
		}
		for (Map<String, Object> ptr : pointers) {
			Long offset = (Long) ptr.get("offset");
			Map<String, Object> existing = provider.getData(offset);
			if (existing == null || Boolean.TRUE.equals(existing.get("__DELETED__"))) {
				continue;
			}
			Object rid = existing.get("MVCC_ROW_ID");
			if (excludedRowIds != null && rid != null && excludedRowIds.contains(rid.toString())) {
				continue;
			}
			long validFrom = ((Number) existing.getOrDefault("MVCC_VALID_FROM", 0L)).longValue();
			long validTo = ((Number) existing.getOrDefault("MVCC_VALID_TO", Long.MAX_VALUE)).longValue();
			if (validFrom <= now && now < validTo) {
				return true;
			}
		}
		return false;
	}

}
