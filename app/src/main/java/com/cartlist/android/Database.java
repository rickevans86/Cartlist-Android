package com.cartlist.android;

import android.util.AtomicFile;
import android.util.Base64;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;

final class Database {
    static final String FILE_NAME="cartlist.encrypted.json";
    static final int MAX_BYTES=12*1024*1024;
    private final AtomicFile local;
    private final AtomicFile backup;
    private char[] password;
    private byte[] salt,key;
    Database(File root){local=new AtomicFile(new File(root,FILE_NAME));backup=new AtomicFile(new File(root,"cartlist.conflict-backup.json"));}
    boolean exists(){return local.getBaseFile().exists();}
    boolean unlocked(){return key!=null;}
    boolean hasBackup(){return backup.getBaseFile().exists();}
    byte[] read() throws Exception{return bounded(local.openRead(),MAX_BYTES);}
    byte[] readBackup() throws Exception{return bounded(backup.openRead(),MAX_BYTES);}
    static byte[] bounded(InputStream input,int max) throws IOException{
        if(input==null)throw new IOException("File could not be opened.");
        try(InputStream in=input; ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];int n;
            while((n=in.read(buf))!=-1){if(out.size()+n>max)throw new IOException("File exceeds size limit.");out.write(buf,0,n);}
            return out.toByteArray();
        }
    }
    static JSONObject validate(String data) throws Exception {
        JSONObject obj=new JSONObject(data);
        JSONArray lists=obj.getJSONArray("lists");
        if(lists.length()<1||lists.length()>1000)throw new IOException("Invalid list count.");
        java.util.HashSet<String> ids=new java.util.HashSet<>();boolean activeFound=false;
        for(int i=0;i<lists.length();i++){
            JSONObject l=lists.getJSONObject(i);String id=l.getString("id");
            if(id.isEmpty()||!ids.add(id)||l.getString("name").trim().isEmpty())throw new IOException("Invalid list.");
            if(id.equals(obj.getString("activeId")))activeFound=true;
            JSONArray items=l.getJSONArray("items");if(items.length()>25000)throw new IOException("Too many products.");
            java.util.HashSet<String> itemIds=new java.util.HashSet<>();
            for(int j=0;j<items.length();j++){
                JSONObject item=items.getJSONObject(j);
                if(!itemIds.add(item.getString("id"))||item.getString("name").trim().isEmpty()||item.getString("shop").trim().isEmpty())throw new IOException("Invalid product.");
                int quantity=item.getInt("qty");if(quantity<1||quantity>999)throw new IOException("Invalid quantity.");
                if(!item.isNull("price")&&(!Double.isFinite(item.getDouble("price"))||item.getDouble("price")<0))throw new IOException("Invalid price.");
                if(!item.isNull("clubPrice")&&(!(item.opt("clubPrice") instanceof Number)||!Double.isFinite(item.getDouble("clubPrice"))||item.getDouble("clubPrice")<0||item.getDouble("clubPrice")>1000000000))throw new IOException("Invalid club price.");
                if(!item.isNull("retailPrice")&&(!(item.opt("retailPrice") instanceof Number)||!Double.isFinite(item.getDouble("retailPrice"))||item.getDouble("retailPrice")<0||item.getDouble("retailPrice")>1000000000))throw new IOException("Invalid retail price.");
            }
        }
        if(!activeFound)throw new IOException("Missing active list.");
        return obj;
    }
    private static String enc(byte[] b){return Base64.encodeToString(b,Base64.NO_WRAP);}
    private static byte[] dec(String s){return Base64.decode(s,Base64.NO_WRAP);}
    private static JSONObject envelope(byte[] data) throws Exception{
        JSONObject e=new JSONObject(new String(data,StandardCharsets.UTF_8));
        if(e.getInt("version")!=1||!"AES-256-GCM".equals(e.getString("cipher"))||!"PBKDF2-HMAC-SHA256".equals(e.getString("kdf"))||e.getInt("iterations")!=Crypto.ITERATIONS)throw new IOException("Unsupported encrypted file.");
        return e;
    }
    private byte[] serialize(String plain) throws Exception{
        byte[] raw=plain.getBytes(StandardCharsets.UTF_8);
        if(raw.length>8*1024*1024)throw new IOException("Database too large.");
        byte[] iv=Crypto.random(Crypto.IV_BYTES);
        byte[] ciphertext;try{ciphertext=Crypto.encrypt(key,iv,raw);}finally{Crypto.wipe(raw);}
        return new JSONObject().put("format","Cartlist").put("version",1).put("cipher","AES-256-GCM").put("kdf","PBKDF2-HMAC-SHA256").put("iterations",Crypto.ITERATIONS).put("salt",enc(salt)).put("iv",enc(iv)).put("ciphertext",enc(ciphertext)).toString().getBytes(StandardCharsets.UTF_8);
    }
    private static String decode(byte[] data,char[] pw) throws Exception{
        JSONObject e=envelope(data);byte[] dKey=Crypto.derive(pw,dec(e.getString("salt")));byte[] bytes=null;
        try{bytes=Crypto.decrypt(dKey,dec(e.getString("iv")),dec(e.getString("ciphertext")));return validate(new String(bytes,StandardCharsets.UTF_8)).toString();}
        finally{Crypto.wipe(dKey);Crypto.wipe(bytes);}
    }
    static String hash(byte[] data) throws Exception{return enc(MessageDigest.getInstance("SHA-256").digest(data));}
    static void writeAtomic(AtomicFile file, byte[] data) throws Exception{
        FileOutputStream out=file.startWrite();
        try{out.write(data);file.finishWrite(out);}
        catch(Exception e){file.failWrite(out);throw e;}
    }
    String create(char[] pw,String json) throws Exception{
        if(exists())throw new IOException("Database already exists.");
        if(pw.length<10)throw new IOException("Use at least 10 characters for your password.");
        validate(json);
        lock();password=pw.clone();salt=Crypto.random(Crypto.SALT_BYTES);key=Crypto.derive(password,salt);
        try{writeAtomic(local,serialize(json));return json;}catch(Exception e){lock();throw e;}
    }
    // Join without creating an empty database or replacing any existing local data.
    String importFirst(byte[] remote,char[] pw) throws Exception{
        if(exists())throw new IOException("Database already exists.");
        String json=decode(remote,pw);JSONObject env=envelope(remote);
        byte[] remoteSalt=dec(env.getString("salt")),remoteKey=Crypto.derive(pw,remoteSalt);
        try{writeAtomic(local,remote);lock();password=pw.clone();salt=remoteSalt;key=remoteKey;return json;}
        catch(Exception e){Crypto.wipe(remoteKey);throw e;}
    }
    String unlock(char[] pw) throws Exception{
        byte[] bytes=read();
        String json=decode(bytes,pw);JSONObject e=envelope(bytes);
        lock();password=pw.clone();salt=dec(e.getString("salt"));key=Crypto.derive(password,salt);return json;
    }
    String inspect(byte[] remote) throws Exception{requireUnlocked();return decode(remote,password);}
    void requireUnlocked() throws IOException{if(!unlocked())throw new IOException("Unlock the database first.");}
    void save(String json) throws Exception{requireUnlocked();JSONObject validated=validate(json);
        // Avoid re-encrypting unchanged data; stable byte hashes are used for sync.
        JSONObject env=envelope(read());byte[] plain=null;try{plain=Crypto.decrypt(key,dec(env.getString("iv")),dec(env.getString("ciphertext")));if(validate(new String(plain,StandardCharsets.UTF_8)).toString().equals(validated.toString()))return;}finally{Crypto.wipe(plain);}
        writeAtomic(local,serialize(validated.toString()));
    }
    String adopt(byte[] remote) throws Exception{
        String json=inspect(remote);JSONObject env=envelope(remote);
        byte[] remoteSalt=dec(env.getString("salt"));byte[] remoteKey=Crypto.derive(password,remoteSalt);
        writeAtomic(backup,read());
        try{writeAtomic(local,remote);Crypto.wipe(key);key=remoteKey;salt=remoteSalt;return json;}
        catch(Exception e){Crypto.wipe(remoteKey);throw e;}
    }
    void backupRemote(byte[] remote) throws Exception{writeAtomic(backup,remote);}
    void lock(){Crypto.wipe(key);key=null;salt=null;if(password!=null)Arrays.fill(password,'\0');password=null;}
}
