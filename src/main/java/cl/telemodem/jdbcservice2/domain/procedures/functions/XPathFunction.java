package cl.telemodem.jdbcservice2.domain.procedures.functions;

import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathFactory;
import javax.xml.xpath.XPathExpression;
import javax.xml.xpath.XPathExpressionException;

import org.apache.calcite.sql.type.SqlTypeName;
import org.xml.sax.InputSource;
import cl.telemodem.jdbcservice2.domain.types.ProcedureExecutor;
import java.io.StringReader;
import java.util.HashMap;
import java.util.Map;

import lombok.extern.log4j.Log4j2;

@Log4j2
public class XPathFunction extends ProcedureExecutor {
	
	public Object run(String contenttext, String xPath) {
		if((contenttext != null) && (xPath != null)) {
			try {
				XPathFactory factory = XPathFactory.newInstance();
				XPath xpath = factory.newXPath();
				XPathExpression expr = xpath.compile(xPath);
				
				InputSource source = new InputSource(new StringReader(contenttext));
				Object result = expr.evaluate(source);
				
				log.info("XPath evaluation successful for path: {}", xPath);
				return result;
			} catch (XPathExpressionException e) {
				log.error("Error evaluating XPath expression: {}", e.getMessage(), e);
				return null;
			}
		} else {
			return null;
		}
	}

	@Override
	public String getComments() {
		return "function XPATH para leer XML";
	}

	@Override
	public Map<String, SqlTypeName> getTypes() {
		//obtener los typos de los parametros de entrada en formato compatible con calcite
		Map<String, SqlTypeName> map = new HashMap<>();
		map.put("CONTENTTEXT", SqlTypeName.VARCHAR);
		map.put("XPATH", SqlTypeName.VARCHAR);
		return map;
	}
}