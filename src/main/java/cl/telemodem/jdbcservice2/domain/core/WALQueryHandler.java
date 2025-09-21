package cl.telemodem.jdbcservice2.domain.core;

import org.springframework.stereotype.Component;

import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;

@Component
public class WALQueryHandler {

		public QueryContextDTO resolveDescribe(QueryContextDTO dto) {
			Boolean collect = dto.getQuery().toUpperCase().trim().startsWith("DESCRIBE ");
            if(collect) {
            	String originalSql = dto.getQuery().substring(9);
            	dto.setQuery(originalSql);
            }
            dto.setCollectStatistics(collect);
            return dto;
		}
		
		public QueryContextDTO resolveWith(QueryContextDTO dto) {
			boolean withMvcc = true; 
			String affectedNode = "all";
            String upper = dto.getQuery().toUpperCase().trim();
            if (upper.matches(".*WITH\\s*\\(.*\\)$") && upper.startsWith("SELECT")) {
                int idx = upper.lastIndexOf("WITH");
                String options = dto.getQuery().substring(idx + 4).trim(); 
                String originalSql = dto.getQuery().substring(0, idx).trim(); 
                dto.setQuery(originalSql);
                if (options.startsWith("(") && options.endsWith(")")) {
                    String inside = options.substring(1, options.length() - 1).trim(); 
                    for (String opt : inside.split(",")) {
                    	//aqui detecto solo with(NO_MVCC)
                        if (opt.trim().equalsIgnoreCase("NO_MVCC")) {
                            withMvcc = false;
                        }
                        if (opt.trim().toUpperCase().startsWith("NODE ")) {
                        	affectedNode = opt.trim().substring("NODE ".length()).trim();
                        }
                    }
                }
            }
            dto.setWithMvcc(withMvcc);
            dto.setAffectedNode(affectedNode);
            return dto;
		}
		
}
