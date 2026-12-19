package com.cartlist.android;

import java.util.*;

/** Three-way merge: preserve unrelated edits; when the same field changed remotely, preserve the remote value. */
final class FirestoreMerge {
    static boolean equal(Object a,Object b){
        if(a instanceof Number&&b instanceof Number)return Double.compare(((Number)a).doubleValue(),((Number)b).doubleValue())==0;
        return Objects.equals(a,b);
    }
    static boolean same(Map<String,Object> a,Map<String,Object> b){
        if(a==null||b==null)return a==b;
        if(!a.keySet().equals(b.keySet()))return false;
        for(String k:a.keySet())if(!equal(a.get(k),b.get(k)))return false;
        return true;
    }
    static final class Decision{
        final Map<String,Object> patch; final boolean create,delete; final int conflicts;
        Decision(Map<String,Object> p,boolean c,boolean d,int n){patch=p;create=c;delete=d;conflicts=n;}
    }
    static Decision merge(Map<String,Object> base,Map<String,Object> local,Map<String,Object> remote){
        Map<String,Object> patch=new HashMap<>();
        if(same(base,local))return new Decision(patch,false,false,0);
        if(same(local,remote))return new Decision(patch,false,false,0);
        if(local==null)return new Decision(patch,false,same(base,remote),same(base,remote)?0:1);
        if(base==null)return remote==null?new Decision(local,true,false,0):new Decision(patch,false,false,1);
        if(remote==null)return new Decision(patch,false,false,1);
        int conflicts=0;
        for(String k:local.keySet()){
            if(equal(base.get(k),local.get(k))||equal(local.get(k),remote.get(k)))continue;
            if(equal(base.get(k),remote.get(k)))patch.put(k,local.get(k));else conflicts++;
        }
        return new Decision(patch,false,false,conflicts);
    }
}
