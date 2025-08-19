package cl.telemodem.jdbcservice2.infraestructure.output.tables;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.concurrent.locks.Lock;
import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;
import com.google.common.collect.Multimap;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.types.MutableTable;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import java.util.HashMap;
import java.util.Optional;
import java.util.Set;

import net.sf.jsqlparser.statement.alter.AlterExpression;
import net.sf.jsqlparser.statement.alter.AlterExpression.ColumnDataType;
import cl.telemodem.jdbcservice2.domain.core.Condition;
import cl.telemodem.jdbcservice2.domain.core.GenericConverter;

public class CollectionMutableTable extends MutableTable {

	private static final long serialVersionUID = 1L;
	private transient final List<Map<String,Object>> data = new ArrayList<>();
	private transient final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();
	private transient final Lock readLock = lock.readLock();
	private transient final Lock writeLock = lock.writeLock();
	
	

	@Override
	public List<Map<String, Object>> select(List<String> columns, int offset, int chunkSize) {
	    readLock.lock();
	    try {
	        int fromIndex = Math.min(offset, data.size());
	        int toIndex = Math.min(offset + chunkSize, data.size());
	        return new ArrayList<>(data.subList(fromIndex, toIndex));
	    } finally {
	        readLock.unlock();
	    }
	}
	@Override
	public void delete(Multimap<Condition.Operator,Condition> conditions) {
		writeLock.lock();
		try {
			if (conditions == null) {
				data.clear();
				return;
			}
			data.removeIf(row -> {
			    if (row == null) return true;
			    var andOr = conditions.keySet();
			    for (Iterator<Condition.Operator> iterator = andOr.iterator(); iterator.hasNext();) {
			    	Condition.Operator cond = iterator.next();
			    	if(cond.equals(Condition.Operator.OR)) {
						// Devuelve true si alguna de las condiciones tipo IN coincide
			    		return conditions.get(cond).stream().anyMatch(c -> comparator.test(c, row));
					} else if(cond.equals(Condition.Operator.AND)) {
						return conditions.get(cond).stream().allMatch(c -> comparator.test(c, row));		
					}
				}
			    return false;
			});
		} finally {
			writeLock.unlock();
		}
	}

	
	public void insert(List<Map<String, Object>> newRows) {
	    writeLock.lock();
	    try {
	        List<Map<String, Object>> transformedRows = new ArrayList<>();
	        for (Map<String, Object> row : newRows) {
	            Map<String, Object> transformedRow = new HashMap<>();
	            for (Map.Entry<String, Object> entry : row.entrySet()) {
	                String columnName = entry.getKey().toUpperCase();
	                Object value = entry.getValue();

	                // Obtengo la definición de tipo
	                Map<String, Object> typeDef = getDataType(columnName);

	                // Creo un GenericConverter según el tipo objetivo
	                Class<?> targetType = (Class<?>) typeDef.get("javaClass"); // asumimos que guardas "type"
	                GenericConverter converter = new GenericConverter(targetType);

	                Object convertedValue = value == null ? null : converter.apply(String.valueOf(value));
	                transformedRow.put(columnName, convertedValue);
	            }
	            transformedRows.add(transformedRow);
	        }

	        // Agrego todas las filas transformadas a la tabla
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

			// Si no hay valores de búsqueda, actualizar todas las filas
			if (conditions.isEmpty()) {
				for (Map<String, Object> row : data) {
					updateRow(row, updatedDatas.get(0), new ArrayList<>(updatedColumns));
				}
				return;
			}

			var andOr = conditions.keySet();
			// Actualizar filas que coincidan con los criterios de búsqueda
			for (Map<String, Object> row : data) {
				Boolean mustUpdate = false;
				for (Iterator<Condition.Operator> iterator = andOr.iterator(); iterator.hasNext();) {
				    	Condition.Operator cond = iterator.next();
				    	if(cond.equals(Condition.Operator.OR)) {
				    		mustUpdate = conditions.get(cond).stream().anyMatch(c -> comparator.test(c, row));
						} else if(cond.equals(Condition.Operator.AND)) {
							mustUpdate = conditions.get(cond).stream().allMatch(c -> comparator.test(c, row));		
						}
				    	
				}
				if (mustUpdate) {
					updateRow(row, updatedDatas.get(0), new ArrayList<>(updatedColumns));
				}
			}
		} finally {
			writeLock.unlock();
		}
	}

	private void updateRow(Map<String, Object> row, Map<String, Object> newValues, List<String> updatedColumns) {
		for (String column : updatedColumns) {
			Object value = newValues.get(column);
            //getDataType valida el tipo de dato
			getDataType(column);
			row.put(column, value);
		}
	}

	@Override
	public void deleteAll() {
		writeLock.lock();
		try {
			data.clear();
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
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var cservice =  appCtx.getBean("engineService", EngineService.class);
		writeLock.lock();
		try {
			var list = expr.getColDataTypeList();
			for (Iterator<ColumnDataType> iterator = list.iterator(); iterator.hasNext();) {
				ColumnDataType columnDataType = iterator.next();
				String columna = columnDataType.getColumnName().toUpperCase();
				String colDataTypeStr = columnDataType.getColDataType().toString();
				int parenIndex = colDataTypeStr.indexOf("(");
				String dataType = (parenIndex != -1) ? colDataTypeStr.substring(0, parenIndex) : colDataTypeStr;
				Optional<Map<String, Object>> tipoSoportadoOpt = cservice.supportedDataTypes().stream()
					    .filter(i -> 
					    dataType.trim().equalsIgnoreCase((String) i.get("name"))
					    )
					    .findFirst();
				if (tipoSoportadoOpt.isEmpty()) {
					 throw new IllegalArgumentException("Tipo de dato no soportado para la columna: " + columna);
				}
				Map<String, Object> datatype = tipoSoportadoOpt.get();
				if (columnSchema.containsKey(columna)) {
					throw new IllegalArgumentException("La columna '" + columna + "' ya existe en la tabla.");
				}
				this.columnSchema.put(columna, SqlTypeName.lookup(datatype.get("calciteType").toString()));
				for (Map<String, Object> row : data) {
					row.put(columna, null);
				}           
			}
		} finally {
			writeLock.unlock();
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
