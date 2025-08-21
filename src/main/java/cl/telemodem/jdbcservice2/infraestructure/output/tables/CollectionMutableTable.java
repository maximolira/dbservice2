package cl.telemodem.jdbcservice2.infraestructure.output.tables;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.concurrent.locks.Lock;
import org.apache.calcite.sql.type.SqlTypeName;
import com.google.common.collect.Multimap;
import cl.telemodem.jdbcservice2.domain.types.MutableTable;
import java.util.HashMap;
import java.util.Set;
import net.sf.jsqlparser.statement.alter.AlterExpression;
import net.sf.jsqlparser.statement.alter.AlterExpression.ColumnDataType;
import cl.telemodem.jdbcservice2.domain.core.Condition;

public class CollectionMutableTable extends MutableTable {

	private static final long serialVersionUID = 1L;
	private transient final List<Map<String,Object>> data = new ArrayList<>();
	private transient final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();
	private transient final Lock readLock = lock.readLock();
	private transient final Lock writeLock = lock.writeLock();
	
	@Override
	public List<Map<String, Object>> select(List<String> columns, int offset, int chunkSize, Long snapshotId) {
	    readLock.lock();
	    try {
	        long snapshot = (snapshotId != null) ? snapshotId : System.currentTimeMillis();
	        List<Map<String, Object>> visibleRows = new ArrayList<>();
	        for (Map<String, Object> row : data) {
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
	    } finally {
	        readLock.unlock();
	    }
	}

	
	

	@Override
	public void delete(Multimap<Condition.Operator,Condition> conditions) {
	    writeLock.lock();
	    try {
	        if (conditions == null) {
	            deleteAll();
	            return;
	        }
	        Long now = System.currentTimeMillis();
	        for (Map<String, Object> row : data) {
	            if (row != null && this.matches(row, conditions)) {
	                row.put("mvcc_valid_to", now);
	            }
	        }
	    } finally {
	        writeLock.unlock();
	    }
	}
	
	public void insert(List<Map<String, Object>> newRows) {
	    writeLock.lock();
	    try {
	        List<Map<String, Object>> transformedRows = new ArrayList<>();
	        for (Map<String, Object> row : newRows) {
	        	Map<String, Object> transformedRow = this.convertRow(row);
	        	transformedRow.put("mvcc_valid_from", new Date().getTime() );
	        	transformedRow.put("mvcc_valid_to", Long.MAX_VALUE );
	            transformedRows.add(transformedRow);
	        }
	        data.addAll(transformedRows);
	    } finally {
	        writeLock.unlock();
	    }
	}

	
	
	
	@Override
	public void update(Multimap<Condition.Operator,Condition> conditions, List<Map<String, Object>> updatedDatas) {
	    writeLock.lock();
	    try {
	        Set<String> updatedColumns = updatedDatas.get(0).keySet();
	        if (conditions.isEmpty()) {
	            List<Map<String, Object>> newRows = new ArrayList<>();
	            long now = System.currentTimeMillis();
	            for (Map<String, Object> row : data) {
	                row.put("mvcc_valid_to", now);
	                var newRow = new HashMap<>(row);
	                newRow.put("mvcc_valid_from", now);
	                newRow.put("mvcc_valid_to", Long.MAX_VALUE);
	                updateRow(newRow, updatedDatas.get(0), new ArrayList<>(updatedColumns));
	                newRows.add(newRow);
	            }
	            data.addAll(newRows);
	            return;
	        }

	        long now = System.currentTimeMillis();
	        List<Map<String, Object>> newRows = new ArrayList<>();

	        for (Map<String, Object> row : data) {
	            if (matches(row, conditions)) {
	                row.put("mvcc_valid_to", now);
	                var newRow = new HashMap<>(row);
	                newRow.put("mvcc_valid_from", now);
	                newRow.put("mvcc_valid_to", Long.MAX_VALUE);
	                updateRow(newRow, updatedDatas.get(0), new ArrayList<>(updatedColumns));
	                newRows.add(newRow);
	            }
	        }

	        data.addAll(newRows);

	    } finally {
	        writeLock.unlock();
	    }
	}

	
	@Override
	public void deleteAll() {
	    writeLock.lock();
	    try {
	        long now = System.currentTimeMillis();
	        for (Map<String, Object> row : data) {
	            if (row != null) {
	                row.put("mvcc_valid_to", now);
	            }
	        }
	    } finally {
	        writeLock.unlock();
	    }
	}

	@Override
	public Map<String, SqlTypeName> getTypes() {
		readLock.lock();
		try {
			return new HashMap<>(columnSchema);
		} finally {
			readLock.unlock();
		}
	}

	@Override
	public void alterAdd(AlterExpression expr) {
	    writeLock.lock();
	    try {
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
	    } finally {
	        writeLock.unlock();
	    }
	}


	private void addColumnToRows(String columnName) {
	    for (Map<String, Object> row : data) {
	        row.put(columnName, null);
	    }
	}

	@Override
	public void alterRemove(AlterExpression expr) {
		writeLock.lock();
		try {
			String columna = expr.getColumnName().toUpperCase();
			if (!columnSchema.containsKey(columna)) {
				throw new IllegalArgumentException("La columna '" + columna + "' no existe en la tabla.");
			}
			columnSchema.remove(columna);
			for (Map<String, Object> row : data) {
				row.remove(columna);
			}
		} finally {
			writeLock.unlock();
		}
	}

	@Override
	public void setComments(String comments) {
		// TODO Auto-generated method stub
		
	}

}
