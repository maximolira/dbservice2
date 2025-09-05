package cl.telemodem.jdbcservice2.domain.model;

import java.util.Map;

import lombok.Data;

@Data
public class ProviderInfoDTO {
	private Long key;
	private Map<String, Object> value;
}
