package cl.telemodem.jdbcservice2.infraestructure.output.tables;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.concurrent.locks.Lock;
import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;

import com.google.common.collect.Multimap;

import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.types.MutableTable;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import java.util.HashMap;
import java.util.Objects;
import java.util.Optional;
import net.sf.jsqlparser.statement.alter.AlterExpression;
import net.sf.jsqlparser.statement.alter.AlterExpression.ColumnDataType;
import cl.telemodem.jdbcservice2.domain.core.Condition;

public class CollectionMutableTable extends MutableTable {

	private final List<Map<String,Object>> data = new ArrayList<>();
	private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();
	private final Lock readLock = lock.readLock();
	private final Lock writeLock = lock.writeLock();
	
	public CollectionMutableTable(String owner, String tablename, Map<String, SqlTypeName> columnSchema) {
		super(owner, tablename, columnSchema);
	}

	@Override
	protected List<Object[]> select(List<String> columns) {
		readLock.lock();
		try {
			return this.selectRowsFrom(data);
		} finally {
			readLock.unlock();
		}
	}

	@SuppressWarnings({ "unchecked", "rawtypes" })
	@Override
	public void delete(Multimap<Condition.Operator,Condition> rowToDelete, Boolean hasWhere) {
		writeLock.lock();
		try {
			if (!hasWhere) {
				data.clear();
				return;
			}
			if (rowToDelete == null || rowToDelete.isEmpty()) {
				return;
			}
			data.removeIf(row -> {
			    if (row == null) return true;

			    var andOr = rowToDelete.keySet();
			    Predicate<Condition> comparator = cond -> {
		            Object rowValue = row.get(cond.getColumn());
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
			    for (Iterator<Condition.Operator> iterator = andOr.iterator(); iterator.hasNext();) {
			    	Condition.Operator cond = iterator.next();
			    	if(cond.equals(Condition.Operator.OR)) {
						// Devuelve true si alguna de las condiciones tipo IN coincide
			    		return rowToDelete.get(cond).stream().anyMatch(comparator);
					} else if(cond.equals(Condition.Operator.AND)) {
						return rowToDelete.get(cond).stream().allMatch(comparator);		
					}
				}
			    return false;
			});
		} finally {
			writeLock.unlock();
		}
	}

	@Override
	public void insert(List<Map<String, Object>> newRows) {
	    // Obtengo el EngineService desde el contexto de Spring
	    ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
	    EngineService engineService = appCtx.getBean(EngineService.class);

	    writeLock.lock();
	    try {
	        List<Map<String, Object>> transformedRows = new ArrayList<>();

	        for (Map<String, Object> row : newRows) {
	            Map<String, Object> transformedRow = new HashMap<>();

	            for (Map.Entry<String, Object> entry : row.entrySet()) {
	                String columnName = entry.getKey().toUpperCase();
	                Object value = entry.getValue();

	                if (!columnSchema.containsKey(columnName)) {
	                    throw new IllegalArgumentException("Columna no existente: " + entry.getKey());
	                }

	                SqlTypeName expectedType = columnSchema.get(columnName);

	                // Busco el tipo soportado en EngineService
	                Map<String, Object> typeDef = engineService.supportedDataTypes().stream()
	                        .filter(t -> t.get("calciteType").equals(expectedType.toString()))
	                        .findFirst()
	                        .orElseThrow(() -> new IllegalArgumentException(
	                                "Tipo de dato no soportado para columna: " + columnName));

	                // Aplico el converter definido
	                @SuppressWarnings("unchecked")
	                Function<String, Object> converter = (Function<String, Object>) typeDef.get("converter");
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
	public void update(List<Map<String, Object>> rowToUpdate, List<String> updatedColumns, List<String> findedValues) {
		writeLock.lock();
		try {
			if (rowToUpdate == null || rowToUpdate.isEmpty() || updatedColumns == null || updatedColumns.isEmpty()) {
				return;
			}

			// Validar que las columnas existan
			for (String column : updatedColumns) {
				if (!columnSchema.containsKey(column)) {
					throw new IllegalArgumentException("Columna de actualización no existente: " + column);
				}
			}

			for (String column : findedValues) {
				if (!columnSchema.containsKey(column)) {
					throw new IllegalArgumentException("Columna de búsqueda no existente: " + column);
				}
			}

			// Si no hay valores de búsqueda, actualizar todas las filas
			if (findedValues.isEmpty()) {
				for (Map<String, Object> row : data) {
					updateRow(row, rowToUpdate.get(0), updatedColumns);
				}
				return;
			}

			// Actualizar filas que coincidan con los criterios de búsqueda
			for (Map<String, Object> row : data) {
				if (matchesSearchCriteria(row, rowToUpdate, findedValues)) {
					updateRow(row, rowToUpdate.get(0), updatedColumns);
				}
			}
		} finally {
			writeLock.unlock();
		}
	}

	private boolean matchesSearchCriteria(Map<String, Object> row, List<Map<String, Object>> searchCriteria, List<String> findedValues) {
		return searchCriteria.stream().anyMatch(criteria -> 
			findedValues.stream().allMatch(column -> {
				Object rowValue = row.get(column);
				Object criteriaValue = criteria.get(column);
				return Objects.equals(rowValue, criteriaValue);
			})
		);
	}

	@SuppressWarnings("rawtypes")
	private void updateRow(Map<String, Object> row, Map<String, Object> newValues, List<String> updatedColumns) {
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var cservice =  appCtx.getBean("engineService", EngineService.class);
		for (String column : updatedColumns) {
			Object value = newValues.get(column);
			
			if (!columnSchema.containsKey(column)) {
                throw new IllegalArgumentException("Columna no existente: " + column);
            }

            SqlTypeName expectedType = columnSchema.get(column);
			boolean supportedTypeExists = cservice.supportedDataTypes().stream()
					.filter(t -> t.get("calciteType").equals(expectedType.toString()))
					.anyMatch(i -> {
						Class clazz = (Class) i.get("javaClass");
			            return clazz.isInstance(value);
			        });
			if (!supportedTypeExists) {
				throw new IllegalArgumentException("Tipo de dato inválido para la columna en actualización: " + column);
			}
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
					    .filter(i -> dataType.equalsIgnoreCase((String) i.get("name")))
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

}
