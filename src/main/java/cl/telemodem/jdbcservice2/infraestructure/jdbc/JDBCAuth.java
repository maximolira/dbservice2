package cl.telemodem.jdbcservice2.infraestructure.jdbc;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

import org.bouncycastle.crypto.digests.SHA256Digest;
import org.json.JSONObject;

public class JDBCAuth {

	private String username;
    private String password;
    private String nurl;
    private Boolean direct;
    private String respondAs;
    public String getRespondAs() {
		return respondAs;
	}

	public Boolean getDirect() {
		return direct;
	}

	public void setDirect(Boolean direct) {
		this.direct = direct;
	}

	public JDBCAuth(String url, String username, String password, Boolean direct, String respondAs){
        this.username = username;
        this.password = password;
        // URL para WebSocket
        this.nurl = url.replace("jdbc:service:", "ws://") + "/ws/jdbc";
        this.direct = direct;
        this.respondAs = respondAs;
    }

    /** Devuelve un token simple para la URL */
    public String createToken() {
        Map<String,String> blindFirm = generateBlind(password, "fixedChallenge");
        JSONObject json = new JSONObject(blindFirm);
        return Base64.getEncoder().encodeToString(json.toString().getBytes(StandardCharsets.UTF_8));
    }

    private Map<String,String> generateBlind(String password, String challenge){
        Map<String,String> map = new HashMap<>();
        String passwordHash = hashSHA256(password);
        String privateKey = generateRandomKey(16);
        String publicKey = hashSHA256(passwordHash + privateKey);
        String challengeHash = hashSHA256(challenge);
        String blindSignature = hashSHA256(publicKey + challengeHash);
        map.put("private_key", privateKey);
        map.put("blind_signature", blindSignature);
        map.put("challenge", challenge);
        map.put("username", username);
        map.put("mode", "included");
        return map;
    }

    private String generateRandomKey(int length) {
        SecureRandom secureRandom = new SecureRandom();
        byte[] key = new byte[length];
        secureRandom.nextBytes(key);
        return bytesToHex(key);
    }

    private String hashSHA256(String input) {
        SHA256Digest digest = new SHA256Digest();
        byte[] hash = new byte[digest.getDigestSize()];
        byte[] inputBytes = input.getBytes(StandardCharsets.UTF_8);
        digest.update(inputBytes, 0, inputBytes.length);
        digest.doFinal(hash, 0);
        return bytesToHex(hash);
    }

    private String bytesToHex(byte[] bytes) {
        StringBuilder hexString = new StringBuilder(2 * bytes.length);
        for (byte b : bytes) {
            String hex = Integer.toHexString(0xff & b);
            if (hex.length() == 1) hexString.append('0');
            hexString.append(hex);
        }
        return hexString.toString();
    }

    public String getUsername() {
        return username;
    }

    public String getNurl() {
        return nurl;
    }
    public String getPassword() {
		return password;
	}
}
