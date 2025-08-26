package cl.telemodem.jdbcservice2.domain.procedures.functions;

import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathFactory;
import javax.xml.xpath.XPathExpression;
import javax.xml.xpath.XPathExpressionException;
import org.xml.sax.InputSource;
import java.io.StringReader;

import lombok.extern.log4j.Log4j2;

@Log4j2
public class XPathFunction {
	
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

}