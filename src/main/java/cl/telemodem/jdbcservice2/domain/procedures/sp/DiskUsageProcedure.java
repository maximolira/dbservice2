package cl.telemodem.jdbcservice2.domain.procedures.sp;

import java.io.File;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;

import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.procedures.VolatileProcedure;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.types.ProcedureExecutor;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;

public class DiskUsageProcedure extends ProcedureExecutor implements VolatileProcedure {

    @Override
    public String getComments() {
        return "Procedimiento para obtener el uso de disco";
    }

    @Override
    public LinkedHashMap<String, SqlTypeName> getTypes() {
        LinkedHashMap<String, SqlTypeName> map = new LinkedHashMap<>();
        map.put("USED_DISK_GB", SqlTypeName.BIGINT);
        map.put("FREE_DISK_GB", SqlTypeName.BIGINT);
        map.put("TOTAL_DISK_GB", SqlTypeName.BIGINT);
        map.put("USABLE_DISK_GB", SqlTypeName.BIGINT);
        return map;
    }

    @Override
    public QueryResultIterator run(QueryContextDTO contextq, Map<String, Object> params, Long snapshot) {
        try {
            ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
            var cservice = appCtx.getBean("engineService", EngineService.class);
            File root = new File(cservice.getUserDir());

            long totalDisk = root.getTotalSpace();
            long freeDisk = root.getFreeSpace();
            long usableDisk = root.getUsableSpace();
            long usedDisk = totalDisk - freeDisk;

            Map<String, Object> diskStats = new HashMap<>();
            diskStats.put("USED_DISK_GB", usedDisk / (1024 * 1024 * 1024));
            diskStats.put("FREE_DISK_GB", freeDisk / (1024 * 1024 * 1024));
            diskStats.put("TOTAL_DISK_GB", totalDisk / (1024 * 1024 * 1024));
            diskStats.put("USABLE_DISK_GB", usableDisk / (1024 * 1024 * 1024));

            // Oneliner: crear QueryResultIterator con fila inventada
            return new QueryResultIterator(
                List.of(diskStats),
                List.of(
                    new QueryResultIterator.ColumnMeta("USED_DISK_GB", "INTEGER", 20, true),
                    new QueryResultIterator.ColumnMeta("FREE_DISK_GB", "INTEGER", 20, true),
                    new QueryResultIterator.ColumnMeta("TOTAL_DISK_GB", "INTEGER", 20, true),
                    new QueryResultIterator.ColumnMeta("USABLE_DISK_GB", "INTEGER", 20, true)
                )
            );

        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
