package com.cartlist.android;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public class FirestoreMergeTest {
  @Test public void differentFieldsMerge(){
    var base=Map.<String,Object>of("name","Milk","price",4,"qty",1);
    var local=Map.<String,Object>of("name","Milk","price",5,"qty",1);
    var remote=Map.<String,Object>of("name","Milk","price",4L,"qty",2);
    var d=FirestoreMerge.merge(base,local,remote);
    assertEquals(Map.of("price",5),d.patch);assertEquals(0,d.conflicts);
  }
  @Test public void conflictingFieldPreservesRemote(){
    var d=FirestoreMerge.merge(Map.of("price",4),Map.of("price",5),Map.of("price",6));
    assertTrue(d.patch.isEmpty());assertEquals(1,d.conflicts);
  }
  @Test public void deletesAndRetries(){
    var base=Map.<String,Object>of("qty",1);
    assertTrue(FirestoreMerge.merge(base,null,base).delete);
    assertEquals(1,FirestoreMerge.merge(base,null,Map.of("qty",2)).conflicts);
    assertEquals(0,FirestoreMerge.merge(null,base,base).conflicts);
    assertTrue(FirestoreMerge.merge(null,base,null).create);
    assertEquals(1,FirestoreMerge.merge(base,Map.of("qty",2),null).conflicts);
  }
}
