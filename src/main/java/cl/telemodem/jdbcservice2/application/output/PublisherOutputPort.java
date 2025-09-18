package cl.telemodem.jdbcservice2.application.output;

public interface PublisherOutputPort extends BackgroundOutputPort{
	public void sendMessage(String destination, byte[] msg);
}
