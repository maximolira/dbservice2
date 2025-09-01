package cl.telemodem.jdbcservice2.application.input;

import java.util.Map;

import org.json.JSONObject;

import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;

public interface SessionPort {
	public JSONObject getSession(String t);
	public Boolean validate(String t, Map<String, JdbcSchema> schemas);
	public String getValidatedUsername(String apiKey);
}
