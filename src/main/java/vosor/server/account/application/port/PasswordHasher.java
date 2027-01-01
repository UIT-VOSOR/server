package vosor.server.account.application.port;

public interface PasswordHasher {

	String hash(String password);

	boolean matches(String password, String passwordHash);

}
