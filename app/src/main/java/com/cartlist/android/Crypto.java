package com.cartlist.android;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/** Version-one encrypted database. Password-derived key, random salt, unique random nonce. */
public final class Crypto {
    public static final int ITERATIONS=600_000, SALT_BYTES=16, IV_BYTES=12;
    private static final byte[] AAD="cartlist-encrypted-json-v1".getBytes(StandardCharsets.UTF_8);
    private static final SecureRandom RANDOM=new SecureRandom();
    private Crypto(){}
    public static byte[] random(int n){byte[] result=new byte[n]; RANDOM.nextBytes(result); return result;}
    public static byte[] derive(char[] password, byte[] salt) throws GeneralSecurityException {
        if(salt.length!=SALT_BYTES)throw new GeneralSecurityException("Invalid salt");
        PBEKeySpec spec=new PBEKeySpec(password,salt,ITERATIONS,256);
        try{return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();}
        finally{spec.clearPassword();}
    }
    public static byte[] encrypt(byte[] key,byte[] iv,byte[] plain) throws GeneralSecurityException {
        return crypt(Cipher.ENCRYPT_MODE,key,iv,plain);
    }
    public static byte[] decrypt(byte[] key,byte[] iv,byte[] encrypted) throws GeneralSecurityException {
        return crypt(Cipher.DECRYPT_MODE,key,iv,encrypted);
    }
    private static byte[] crypt(int mode,byte[] key,byte[] iv,byte[] input) throws GeneralSecurityException{
        if(key.length!=32||iv.length!=IV_BYTES)throw new GeneralSecurityException("Invalid key or nonce");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,iv));
        cipher.updateAAD(AAD);
        return cipher.doFinal(input);
    }
    public static void wipe(byte[] b){if(b!=null)Arrays.fill(b,(byte)0);}
}
