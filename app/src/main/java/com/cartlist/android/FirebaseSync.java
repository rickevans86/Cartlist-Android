package com.cartlist.android;

import android.content.Context;
import android.content.SharedPreferences;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.*;
import org.json.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

final class FirebaseSync {
    private final Context context;
    private final SharedPreferences config;
    private final ExecutorService executor=Executors.newSingleThreadExecutor();
    private FirebaseApp app;
    private FirebaseAuth auth;
    private FirebaseFirestore firestore;
    private final Map<String,ListenerRegistration> watchers=new HashMap<>();
    private Consumer<JSONObject> callback;
    private static final String[] FIELDS={"id","name","shop","price","currency","qty","url","notes","image","done"};
    FirebaseSync(Context context){this.context=context.getApplicationContext();config=this.context.getSharedPreferences("firebase_config",Context.MODE_PRIVATE);}
    void submit(String action,String raw,Consumer<JSONObject> cb){
        executor.execute(()->{
            try{
                JSONObject arg=new JSONObject(raw==null||raw.isEmpty()?"{}":raw);
                JSONObject response=perform(action,arg);
                cb.accept(response.put("ok",true));
            }catch(Exception e){
                Throwable cause=e instanceof ExecutionException&&e.getCause()!=null?e.getCause():e;
                try{cb.accept(new JSONObject().put("ok",false).put("message",cause instanceof TimeoutException?"Firebase unavailable or timed out. Local changes are kept.":String.valueOf(cause.getMessage())));}catch(Exception ignored){}
            }
        });
    }
    void setWatchCallback(Consumer<JSONObject> callback){this.callback=callback;}
    void pause(){executor.execute(this::stopWatchers);}
    void close(){executor.execute(this::stopWatchers);executor.shutdown();}
    private void stopWatchers(){for(ListenerRegistration r:watchers.values())r.remove();watchers.clear();}
    private JSONObject configuredOptions(String raw)throws Exception{
        JSONObject json=new JSONObject(raw);JSONObject info=json.getJSONObject("project_info");
        String project=info.getString("project_id");
        JSONArray clients=json.getJSONArray("client");JSONObject chosen=null;
        for(int i=0;i<clients.length();i++){
            JSONObject c=clients.getJSONObject(i);
            JSONObject android=c.getJSONObject("client_info").optJSONObject("android_client_info");
            if(android!=null&&context.getPackageName().equals(android.optString("package_name"))){chosen=c;break;}
        }
        if(chosen==null)throw new IllegalArgumentException("Configuration does not contain com.cartlist.android.");
        String appId=chosen.getJSONObject("client_info").getString("mobilesdk_app_id");
        String apiKey=chosen.getJSONArray("api_key").getJSONObject(0).getString("current_key");
        if(!project.matches("[a-z0-9-]{4,63}")||!appId.matches("1:[0-9]+:android:[A-Za-z0-9]+")||apiKey.length()<20)throw new IllegalArgumentException("Invalid Firebase Android configuration.");
        return new JSONObject().put("projectId",project).put("appId",appId).put("apiKey",apiKey);
    }
    private void init()throws Exception{
        if(app!=null)return;
        String raw=config.getString("options","");if(raw.isEmpty())throw new IllegalStateException("Configure Firebase first.");
        JSONObject options=new JSONObject(raw);
        FirebaseOptions opts=new FirebaseOptions.Builder().setProjectId(options.getString("projectId")).setApplicationId(options.getString("appId")).setApiKey(options.getString("apiKey")).build();
        try{app=FirebaseApp.getInstance("cartlist");}catch(IllegalStateException e){app=FirebaseApp.initializeApp(context,opts,"cartlist");}
        auth=FirebaseAuth.getInstance(app);firestore=FirebaseFirestore.getInstance(app);
        // The app's own encrypted JSON provides the durable offline cache; don't persist a second plaintext cache.
        firestore.setFirestoreSettings(new FirebaseFirestoreSettings.Builder().setPersistenceEnabled(false).build());
    }
    private JSONObject status()throws Exception{
        if(config.getString("options","").isEmpty())return new JSONObject().put("configured",false);
        init();FirebaseUser user=auth.getCurrentUser();
        return new JSONObject().put("configured",true).put("project",app.getOptions().getProjectId()).put("uid",user==null?"":user.getUid()).put("email",user==null?"":user.getEmail());
    }
    private FirebaseUser user(){FirebaseUser u=auth.getCurrentUser();if(u==null)throw new IllegalStateException("Sign in to Firebase first.");return u;}
    private static <T>T await(Task<T> t)throws Exception{return Tasks.await(t,25,TimeUnit.SECONDS);}
    private DocumentReference list(String id){return firestore.collection("lists").document(id);}
    private DocumentReference member(String id,String uid){return list(id).collection("members").document(uid);}
    private DocumentReference index(String uid,String id){return firestore.collection("users").document(uid).collection("sharedLists").document(id);}
    private static String id(String s){if(s==null||!s.matches("[A-Za-z0-9_-]{1,100}"))throw new IllegalArgumentException("Invalid identifier.");return s;}
    private static Map<String,Object> map(Object... fields){Map<String,Object> result=new HashMap<>();for(int i=0;i<fields.length;i+=2)result.put((String)fields[i],fields[i+1]);return result;}
    private static Map<String,Object> item(JSONObject j)throws Exception{
        Map<String,Object> m=new HashMap<>();
        for(String k:FIELDS){Object v=j.opt(k);m.put(k,v==null||v==JSONObject.NULL?null:v);}
        if(j.has("clubPrice"))m.put("clubPrice",j.isNull("clubPrice")?null:j.opt("clubPrice"));
        if(j.has("retailPrice"))m.put("retailPrice",j.isNull("retailPrice")?null:j.opt("retailPrice"));
        m.put("id",id(j.getString("id")));
        return m;
    }
    private static Map<String,Object> item(DocumentSnapshot s){if(!s.exists())return null;Map<String,Object> m=new HashMap<>();for(String k:FIELDS)m.put(k,s.get(k));if(s.contains("clubPrice"))m.put("clubPrice",s.get("clubPrice"));if(s.contains("retailPrice"))m.put("retailPrice",s.get("retailPrice"));return m;}
    private static Map<String,Map<String,Object>> items(JSONObject l)throws Exception{
        Map<String,Map<String,Object>> map=new HashMap<>();if(l==null)return map;
        JSONArray arr=l.optJSONArray("items");if(arr==null)return map;
        for(int i=0;i<arr.length();i++){Map<String,Object> v=item(arr.getJSONObject(i));map.put((String)v.get("id"),v);}
        return map;
    }
    private JSONObject create(String name,String id)throws Exception{
        FirebaseUser u=user();String uid=u.getUid();if(name.trim().isEmpty()||name.length()>80)throw new IllegalArgumentException("Invalid list name.");
        WriteBatch b=firestore.batch();
        b.set(list(id),map("owner",uid,"name",name));
        b.set(member(id,uid),map("role","owner","email",u.getEmail()==null?"":u.getEmail(),"invite",""));
        b.set(index(uid,id),map("role","owner"));
        await(b.commit());
        return new JSONObject().put("listId",id).put("name",name).put("role","owner");
    }
    private JSONObject createInvite(String listId)throws Exception{
        String token=UUID.randomUUID().toString().replace("-","")+UUID.randomUUID().toString().replace("-","");
        await(list(listId).collection("invites").document(token).set(map("expiresAt",new Timestamp(new Date(System.currentTimeMillis()+7L*86400000)))));
        return new JSONObject().put("code",listId+"."+token);
    }
    private JSONObject join(String code)throws Exception{
        FirebaseUser u=user();String[] parts=code.trim().split("\\.",-1);
        if(parts.length!=2||!parts[1].matches("[a-f0-9]{64}"))throw new IllegalArgumentException("Invalid invitation code.");
        String listId=id(parts[0]),uid=u.getUid();
        DocumentSnapshot existing=await(index(uid,listId).get(Source.SERVER));
        if(existing.exists())return new JSONObject().put("listId",listId);
        WriteBatch b=firestore.batch();
        b.set(member(listId,uid),map("role","editor","email",u.getEmail()==null?"":u.getEmail(),"invite",parts[1]));
        b.set(index(uid,listId),map("role","editor"));
        b.delete(list(listId).collection("invites").document(parts[1]));
        await(b.commit());return new JSONObject().put("listId",listId);
    }
    private JSONObject members(String id)throws Exception{
        JSONArray array=new JSONArray();
        for(DocumentSnapshot d:await(list(id).collection("members").get(Source.SERVER)).getDocuments())
            array.put(new JSONObject().put("uid",d.getId()).put("email",d.getString("email")).put("role",d.getString("role")));
        return new JSONObject().put("members",array);
    }
    private void revoke(String listId,String uid)throws Exception{
        WriteBatch b=firestore.batch();b.delete(member(listId,uid));b.delete(index(uid,listId));await(b.commit());
    }
    private int reconcile(String listId,JSONObject local,JSONObject base)throws Exception{
        if(local==null||base==null)return 0;
        int conflicts=0;
        String localName=local.getString("name"),baseName=base.getString("name");
        if(!localName.equals(baseName))conflicts+=await(firestore.runTransaction(t->{
            DocumentReference ref=list(listId);DocumentSnapshot d=t.get(ref);String current=d.getString("name");
            if(localName.equals(current))return 0;
            if(baseName.equals(current)){t.update(ref,"name",localName);return 0;}return 1;
        }));
        Map<String,Map<String,Object>> prior=items(base),now=items(local);
        Set<String> keys=new HashSet<>(prior.keySet());keys.addAll(now.keySet());
        for(String itemId:keys){
            Map<String,Object> before=prior.get(itemId),after=now.get(itemId);
            if(FirestoreMerge.same(before,after))continue;
            DocumentReference ref=list(listId).collection("items").document(itemId);
            conflicts+=await(firestore.runTransaction(t->{
                Map<String,Object> remote=item(t.get(ref));
                FirestoreMerge.Decision d=FirestoreMerge.merge(before,after,remote);
                if(d.create)t.set(ref,d.patch);
                else if(d.delete)t.delete(ref);
                else if(!d.patch.isEmpty())t.update(ref,d.patch);
                return d.conflicts;
            }));
        }
        return conflicts;
    }
    private JSONObject sync(JSONObject arg)throws Exception{
        FirebaseUser u=user();String uid=u.getUid();
        if(!uid.equals(arg.optString("uid")))throw new IllegalStateException("Firebase account changed; reconnect the correct account.");
        JSONObject local=arg.optJSONObject("local"),base=arg.optJSONObject("base");
        if(local==null)local=new JSONObject();if(base==null)base=new JSONObject();
        QuerySnapshot memberships=await(firestore.collection("users").document(uid).collection("sharedLists").get(Source.SERVER));
        JSONArray remote=new JSONArray();Set<String> ids=new HashSet<>();int conflicts=0;
        for(DocumentSnapshot idx:memberships.getDocuments()){
            String listId=id(idx.getId());ids.add(listId);
            conflicts+=reconcile(listId,local.optJSONObject(listId),base.optJSONObject(listId));
            DocumentSnapshot meta=await(list(listId).get(Source.SERVER));if(!meta.exists())continue;
            JSONArray products=new JSONArray();
            for(DocumentSnapshot d:await(list(listId).collection("items").get(Source.SERVER)).getDocuments()){
                JSONObject product=new JSONObject(item(d));
                // JSONObject(Map) may omit nulls on Android; ensure unknown price stays null.
                if(d.get("price")==null)product.put("price",JSONObject.NULL);
                if(d.contains("clubPrice")&&d.get("clubPrice")==null)product.put("clubPrice",JSONObject.NULL);
                if(d.contains("retailPrice")&&d.get("retailPrice")==null)product.put("retailPrice",JSONObject.NULL);
                products.put(product);
            }
            remote.put(new JSONObject().put("id",listId).put("name",meta.getString("name")).put("items",products).put("cloud",true).put("cloudRole",idx.getString("role")));
        }
        watch(uid,ids);
        return new JSONObject().put("lists",remote).put("conflicts",conflicts).put("uid",uid);
    }
    private void changed(){Consumer<JSONObject> cb=callback;if(cb!=null)try{cb.accept(new JSONObject().put("changed",true));}catch(Exception ignored){}}
    private void watch(String uid,Set<String> ids){
        Set<String> desired=new HashSet<>();desired.add("index");
        for(String id:ids){desired.add("m:"+id);desired.add("i:"+id);}
        for(String key:new HashSet<>(watchers.keySet()))if(!desired.contains(key))watchers.remove(key).remove();
        if(!watchers.containsKey("index"))watchers.put("index",firestore.collection("users").document(uid).collection("sharedLists").addSnapshotListener((s,e)->{if(e==null&&s!=null&&!s.getMetadata().isFromCache())changed();}));
        for(String id:ids){
            if(!watchers.containsKey("m:"+id))watchers.put("m:"+id,list(id).addSnapshotListener((s,e)->{if(e==null&&s!=null&&!s.getMetadata().isFromCache())changed();}));
            if(!watchers.containsKey("i:"+id))watchers.put("i:"+id,list(id).collection("items").addSnapshotListener((s,e)->{if(e==null&&s!=null&&!s.getMetadata().isFromCache())changed();}));
        }
    }
    private JSONObject perform(String action,JSONObject a)throws Exception{
        if("status".equals(action))return status();
        if("configure".equals(action)){
            JSONObject opts=configuredOptions(a.getString("json"));String prior=config.getString("options","");
            if(!prior.isEmpty()&&!new JSONObject(prior).getString("projectId").equals(opts.getString("projectId")))throw new IllegalStateException("This device is already configured for a different Firebase project.");
            config.edit().putString("options",opts.toString()).apply();return status();
        }
        init();
        switch(action){
            case "signin": await(auth.signInWithEmailAndPassword(a.getString("email"),a.getString("password")));return status();
            case "signup": await(auth.createUserWithEmailAndPassword(a.getString("email"),a.getString("password")));return status();
            case "signout":stopWatchers();auth.signOut();return status();
            case "reset":await(auth.sendPasswordResetEmail(a.getString("email")));return new JSONObject().put("message","If the account exists, check your email.");
            case "create":return create(a.getString("name"),id(a.getString("id")));
            case "invite":return createInvite(id(a.getString("id")));
            case "join":return join(a.getString("code"));
            case "members":return members(id(a.getString("id")));
            case "revoke":revoke(id(a.getString("id")),id(a.getString("uid")));return new JSONObject();
            case "sync":return sync(a);
            default:throw new IllegalArgumentException("Unsupported Firebase action.");
        }
    }
}
