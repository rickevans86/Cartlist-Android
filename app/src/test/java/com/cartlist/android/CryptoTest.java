package com.cartlist.android;
import org.junit.Test;
import static org.junit.Assert.*;
import java.nio.charset.StandardCharsets;
public class CryptoTest {
 @Test public void roundTripAndTamper() throws Exception{
  char[] password="correct long password".toCharArray();
  byte[] salt=Crypto.random(16),iv=Crypto.random(12),key=Crypto.derive(password,salt);
  byte[] plaintext="{\"lists\":[]}".getBytes(StandardCharsets.UTF_8);
  byte[] encrypted=Crypto.encrypt(key,iv,plaintext);
  assertArrayEquals(plaintext,Crypto.decrypt(key,iv,encrypted));
  byte[] wrong=Crypto.derive("wrong password".toCharArray(),salt);
  try{Crypto.decrypt(wrong,iv,encrypted);fail("Wrong password accepted");}catch(java.security.GeneralSecurityException expected){}
  encrypted[0]^=1;
  try{Crypto.decrypt(key,iv,encrypted);fail("Tampered file accepted");}catch(java.security.GeneralSecurityException expected){}
 }
 @Test public void syncConflicts(){
  assertEquals(SyncDecision.Action.SAME,SyncDecision.choose("a","a","","",true));
  assertEquals(SyncDecision.Action.CONFLICT,SyncDecision.choose("a","b","","",true));
  assertEquals(SyncDecision.Action.PUSH,SyncDecision.choose("b","a","a","a",true));
  assertEquals(SyncDecision.Action.PULL,SyncDecision.choose("a","b","a","a",true));
  assertEquals(SyncDecision.Action.CONFLICT,SyncDecision.choose("b","c","a","a",true));
  assertEquals(SyncDecision.Action.READ_ONLY_DIRTY,SyncDecision.choose("b","a","a","a",false));
 }
}
