package com.loopai.security;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

/** Salted PBKDF2-SHA256. The format contains no plaintext password. */
public final class PasswordHasher {
    private static final int ITERATIONS=600_000;
    private static final SecureRandom RANDOM=new SecureRandom();
    private PasswordHasher() { }
    public static String hash(char[] password) {
        if(password==null || password.length<10 || password.length>128)
            throw new IllegalArgumentException("신규 비밀번호는 10~128자로 입력해 주세요.");
        byte[] saltBytes=new byte[16]; RANDOM.nextBytes(saltBytes);
        String salt=Base64.getUrlEncoder().withoutPadding().encodeToString(saltBytes);
        byte[] derived=derive(password,salt,ITERATIONS);
        try { return "pbkdf2_sha256$"+ITERATIONS+"$"+salt+"$"+Base64.getEncoder().encodeToString(derived); }
        finally { Arrays.fill(derived,(byte)0); }
    }
    public static boolean verify(char[] password,String encoded) {
        if(password==null || encoded==null) return false;
        byte[] expected=null, actual=null;
        try {
            String[] parts=encoded.split("\\$",-1);
            if(parts.length!=4 || !parts[0].equals("pbkdf2_sha256") || !parts[2].matches("[A-Za-z0-9_-]{16,64}")) return false;
            int iterations=Integer.parseInt(parts[1]);
            if(iterations<100_000 || iterations>2_000_000) return false;
            expected=Base64.getDecoder().decode(parts[3]);
            if(expected.length!=32) return false;
            actual=derive(password,parts[2],iterations);
            return MessageDigest.isEqual(expected,actual);
        } catch(IllegalArgumentException invalid) { return false; }
        finally { if(expected!=null) Arrays.fill(expected,(byte)0); if(actual!=null) Arrays.fill(actual,(byte)0); }
    }
    private static byte[] derive(char[] password,String salt,int iterations) {
        PBEKeySpec spec=new PBEKeySpec(password,salt.getBytes(StandardCharsets.UTF_8),iterations,256);
        try { return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded(); }
        catch(GeneralSecurityException unavailable) { throw new IllegalStateException("비밀번호 보호 기능을 사용할 수 없습니다."); }
        finally { spec.clearPassword(); }
    }
}
