package cl.telemodem.jdbcservice2.infraestructure.jdbc;

public class JDBCRedirectException extends Exception {
    private static final long serialVersionUID = 1L;
    private final String leaderUrl;

    public JDBCRedirectException(String leaderUrl) {
        super("Redirect to leader: " + leaderUrl);
        this.leaderUrl = leaderUrl;
    }

    public String getLeaderUrl() {
        return leaderUrl;
    }
}
