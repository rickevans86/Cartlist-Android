package com.cartlist.android;

/** Compare encrypted file hashes against the last successfully observed common version. */
final class SyncDecision {
    enum Action { SAME, PULL, PUSH, CONFLICT, READ_ONLY_DIRTY }
    static Action choose(String local,String remote,String baseLocal,String baseRemote,boolean writable){
        if(local.equals(remote))return Action.SAME;
        if(baseLocal.isEmpty()||baseRemote.isEmpty())return Action.CONFLICT;
        boolean localChanged=!local.equals(baseLocal), remoteChanged=!remote.equals(baseRemote);
        if(remoteChanged&&localChanged)return Action.CONFLICT;
        if(remoteChanged)return Action.PULL;
        if(localChanged)return writable?Action.PUSH:Action.READ_ONLY_DIRTY;
        return Action.CONFLICT;
    }
}
