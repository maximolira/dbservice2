package cl.telemodem.jdbcservice2.domain.procedures.sp;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.calcite.sql.type.SqlTypeName;

import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.procedures.VolatileProcedure;
import cl.telemodem.jdbcservice2.domain.types.ProcedureExecutor;

public class MemoryUsageProcedure extends ProcedureExecutor implements VolatileProcedure {

    @Override
    public String getComments() {
        return "Procedimiento para obtener el uso de memoria";
    }

    @Override
    public LinkedHashMap<String, SqlTypeName> getTypes() {
        LinkedHashMap<String, SqlTypeName> map = new LinkedHashMap<>();
        return map;
    }

    @Override
    public QueryResultIterator run(QueryContextDTO contextq, Map<String, Object> params, Long snapshot) {
        try {
            Runtime runtime = Runtime.getRuntime();
            long totalMemory = runtime.totalMemory();     // memoria total asignada a la JVM
            long freeMemory = runtime.freeMemory();       // memoria libre dentro de la JVM
            long usedMemory = totalMemory - freeMemory;   // memoria usada
            long maxMemory = runtime.maxMemory();         // memoria máxima que la JVM puede usar

            Map<String, Object> memoryStats = new HashMap<>();
            memoryStats.put("USED_MEMORY_MB", Long.valueOf( usedMemory / (1024 * 1024)).toString());
            memoryStats.put("FREE_MEMORY_MB", Long.valueOf(freeMemory / (1024 * 1024)).toString());
            memoryStats.put("TOTAL_MEMORY_MB", Long.valueOf(totalMemory / (1024 * 1024)).toString());
            memoryStats.put("MAX_MEMORY_MB", Long.valueOf( maxMemory / (1024 * 1024)).toString());

            // Oneliner: crear QueryResultIterator con fila inventada
            return new QueryResultIterator(
                List.of(memoryStats),
                List.of(
                    new QueryResultIterator.ColumnMeta("USED_MEMORY_MB", "VARCHAR",  Long.valueOf( usedMemory / (1024 * 1024)).toString().length(), true),
                    new QueryResultIterator.ColumnMeta("FREE_MEMORY_MB", "VARCHAR", Long.valueOf(freeMemory / (1024 * 1024)).toString().length(), true),
                    new QueryResultIterator.ColumnMeta("TOTAL_MEMORY_MB", "VARCHAR", Long.valueOf(totalMemory / (1024 * 1024)).toString().length(), true),
                    new QueryResultIterator.ColumnMeta("MAX_MEMORY_MB", "VARCHAR",  Long.valueOf( maxMemory / (1024 * 1024)).toString().length(), true)
                )
            );
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
