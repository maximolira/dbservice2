package cl.telemodem.jdbcservice2.domain.types;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Set;
import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;
import com.google.common.collect.Multimap;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import net.sf.jsqlparser.statement.alter.AlterExpression;
import net.sf.jsqlparser.statement.alter.AlterExpression.ColumnDataType;
import cl.telemodem.jdbcservice2.domain.core.Condition;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.application.output.DataProviderOutputPort;

public class SaveableMutableTable extends MutableTable {

	private static final long serialVersionUID = 1L;
	private transient DataProviderOutputPort provider;;
	
	@Override
	public void attach(DataProviderOutputPort provider) {
		this.provider = provider;
	}
	
	@Override
	public List<Map<String, Object>> select(List<String> columns, int offset, int chunkSize, Long snapshotId) {
	        long snapshot = (snapshotId != null) ? snapshotId : System.currentTimeMillis();
	        List<Map<String, Object>> visibleRows = new ArrayList<>();
	        for (Map<String, Object> row : provider.getData(offset, chunkSize)) {
	            if (row == null) continue;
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
	        int fromIndex = Math.min(offset, visibleRows.size());
	        int toIndex   = Math.min(offset + chunkSize, visibleRows.size());
	        return new ArrayList<>(visibleRows.subList(fromIndex, toIndex));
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
	     provider.addAll(transformedRows);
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
	    provider.addAll(newRows);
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
		provider.addAll(newRows);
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

}
