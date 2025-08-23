package cl.telemodem.jdbcservice2.domain.services;

import java.util.HashMap;
import java.time.ZoneId;
import java.util.concurrent.ScheduledFuture;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.support.CronTrigger;
import org.springframework.stereotype.Service;
import lombok.extern.log4j.Log4j2;

@Log4j2
@Service
public class SchedulerService {
	
	@Autowired
	private EngineService engine;
	
	private static final TaskScheduler scheduler = createScheduler();
	private final Map<String, ScheduledFuture<?>> scheduledTasks = new HashMap<>();
	private final List<Map<String, String>> scheduled = new ArrayList<>();
	
	public List<Map<String, String>> getScheduled() {
		return scheduled;
	}

	private static TaskScheduler createScheduler() {
		ThreadPoolTaskScheduler taskScheduler = new ThreadPoolTaskScheduler();
		taskScheduler.setPoolSize(5);
		taskScheduler.initialize();
		return taskScheduler;
	}
	
	public void scheduledStatement(String name, String sqlStr, String cronStr) {
		if(name == null || name.isBlank()) {
			throw new RuntimeException("name of schedule is empty");
		}
		log.info("Scheduled SP: {}", name);
		try {
			unscheduledStatement(name);	
		} catch (Exception e2) {
			log.info("Scheduled SP: {} not exists", name);
		}
		Map<String, String> map = new HashMap<>();
		map.put("NAME", name);
		map.put("SQL", sqlStr);
		map.put("CRON", cronStr);
		
		ScheduledFuture<?> task = scheduler.schedule(
			() -> {
				try {
					engine.executeStatements(sqlStr, engine.getDefaultUsername());
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			},
			new CronTrigger(cronStr, ZoneId.systemDefault())
		);
		
		scheduledTasks.put(name, task);
		scheduled.add(map);
	}

	public void unscheduledStatement(String name) {
		if(name == null || name.isBlank()) {
			throw new RuntimeException("name of schedule is empty");
		}
		ScheduledFuture<?> task = scheduledTasks.remove(name);
		if (task != null) {
			task.cancel(false);
			log.info("Cancelled scheduled task: {}", name);
		} else {
			log.warn("No scheduled task found with name: {}", name);
		}
		
		// También eliminamos de la lista de tareas programadas
		scheduled.removeIf(map -> name.equals(map.get("NAME")));
	}
}
