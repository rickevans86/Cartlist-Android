package com.cartlist.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.CharBuffer;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Device-only password storage: encrypted with a non-exportable Android Keystore key. */
final class SavedPassword {
    private static final String ALIAS="cartlist.database.unlock.v1";
    private final SharedPreferences prefs;
    SavedPassword(Context context){prefs=context.getSharedPreferences("saved_unlock",Context.MODE_PRIVATE);}
    boolean exists(){return prefs.contains("ciphertext")&&prefs.contains("iv");}
    private KeyStore store()throws Exception{KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);return ks;}
    private SecretKey key(boolean create)throws Exception{
        KeyStore ks=store();SecretKey key=(SecretKey)ks.getKey(ALIAS,null);
        if(key!=null)return key;
        if(!create)throw new java.security.KeyStoreException("Saved key is no longer available.");
        KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return gen.generateKey();
    }
    void save(char[] password)throws Exception{
        ByteBuffer encoded=StandardCharsets.UTF_8.encode(CharBuffer.wrap(password));byte[] raw=new byte[encoded.remaining()];encoded.get(raw);
        try{
            Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key(true));
            if(!prefs.edit().putString("iv",Base64.encodeToString(c.getIV(),Base64.NO_WRAP))
                .putString("ciphertext",Base64.encodeToString(c.doFinal(raw),Base64.NO_WRAP)).commit())
                throw new java.io.IOException("Could not save unlock key.");
        }finally{Arrays.fill(raw,(byte)0);if(encoded.hasArray())Arrays.fill(encoded.array(),(byte)0);}
    }
    char[] load()throws Exception{
        if(!exists())throw new java.io.IOException("No saved unlock key.");
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,Base64.decode(prefs.getString("iv",""),Base64.NO_WRAP)));
        byte[] raw=c.doFinal(Base64.decode(prefs.getString("ciphertext",""),Base64.NO_WRAP));
        try{CharBuffer decoded=StandardCharsets.UTF_8.decode(ByteBuffer.wrap(raw));char[] password=new char[decoded.remaining()];decoded.get(password);if(decoded.hasArray())Arrays.fill(decoded.array(),'\0');return password;}
        finally{Arrays.fill(raw,(byte)0);}
    }
    void forget()throws Exception{
        // Delete both the wrapping key and ciphertext; neither can recover the password alone.
        try{store().deleteEntry(ALIAS);}finally{
            if(!prefs.edit().clear().commit())throw new java.io.IOException("Could not clear saved unlock settings.");
        }
    }
}
