package nz.co.fordwalls.hub;

import android.content.Context;
import android.util.AtomicFile;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;
import java.net.URL;

final class Catalogue {
    // Production enablement requires an owner-approved public key and deployed signed endpoint.
    static final String URL = "https://raw.githubusercontent.com/sargteapot/Fw-hubapp/catalogue-live/catalogue-signed.json";
    static final String PINNED_URL="https://raw.githubusercontent.com/sargteapot/Fw-hubapp/catalogue-verified/catalogue.json";
    static final String PUBLIC_KEY = BuildConfig.CATALOGUE_PUBLIC_KEY;
    static final int MAX = 1024*1024;
    final Context context;
    final android.content.SharedPreferences checkPreferences;
    volatile long lastSuccessfulCheck;
    final AtomicFile cache,pinnedCache;
    JSONObject baseline; boolean pinnedFeed=false;
    final Map<String,JSONObject> directOffers=new HashMap<>();
    final Map<String,Long> directChecked=new HashMap<>();
    final Map<String,JSONArray> historicalOffers=new HashMap<>();
    final Map<String,Long> historicalChecked=new HashMap<>();
    volatile String directStatus="";
    volatile boolean includeAlpha=true;
    synchronized void setIncludeAlpha(boolean value){if(includeAlpha!=value){includeAlpha=value;directOffers.clear();directChecked.clear();historicalOffers.clear();historicalChecked.clear();directStatus="";}}
    boolean channelAllows(JSONObject r){return r!=null&&ReleaseChannel.allows(includeAlpha,r.optString("versionName"),r.has("prerelease")&&!r.optBoolean("prerelease",true));}
    volatile JSONObject data;
    volatile boolean trusted=false, bundled=false;
    Catalogue(Context c) throws Exception {
        context=c; checkPreferences=c.getSharedPreferences("catalogue-checks",Context.MODE_PRIVATE); lastSuccessfulCheck=checkPreferences.getLong("lastSuccessfulCheck",0L); cache=new AtomicFile(new File(c.getFilesDir(),"catalogue-signed.json")); pinnedCache=new AtomicFile(new File(c.getFilesDir(),"catalogue-pinned.json"));
        try(InputStream in=c.getAssets().open("catalogue.json")) {data=new JSONObject(new String(read(in,MAX),StandardCharsets.UTF_8)); validate(data);}
        // Permanent APK signing authenticates this release-only CI-verified bootstrap.
        if(BuildConfig.VERIFIED_BOOTSTRAP &&
           (c.getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)==0) {
            try(InputStream in=c.getAssets().open("verified-catalogue.json")) {
                JSONObject verified=new JSONObject(new String(read(in,MAX),StandardCharsets.UTF_8));
                validate(verified);
                if(verified.getLong("sequence")<=0 || verified.getLong("expiresAt")<=verified.getLong("sequence"))
                    throw new SecurityException("Invalid packaged catalogue");
                data=verified; baseline=verified; trusted=true; bundled=true;
            }
        }
        if(!PUBLIC_KEY.isEmpty()) try { accept(cache.readFully(),false); } catch(Exception ignored){}
        else if(baseline!=null)try{acceptPinned(pinnedCache.readFully(),false);}catch(Exception ignored){}
    }
    static byte[] read(InputStream in,int max) throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream(); byte[] b=new byte[8192]; int n;
        while((n=in.read(b))!=-1){ if(out.size()+n>max)throw new IOException("Size limit exceeded");out.write(b,0,n);} return out.toByteArray();
    }
    static boolean safeIcon(String icon){if(Trust.secureHost(icon,"apps.fordwalls.co.nz"))return true;try{return Trust.secureHost(icon,"raw.githubusercontent.com")&&new java.net.URI(icon).getPath().matches("/sargteapot/[A-Za-z0-9._-]+/[a-f0-9]{40}/[A-Za-z0-9_-]+(/[A-Za-z0-9_-]+)*\\.(png|webp|svg)");}catch(Exception e){return false;}}
    static void validate(JSONObject o) throws Exception {
        if(o.getInt("schema")!=1 || o.getLong("sequence")<0) throw new IOException("Unsupported catalogue");
        o.getLong("expiresAt"); JSONArray a=o.getJSONArray("apps"); if(a.length()>250)throw new IOException("Too many apps");
        Set<String> ids=new HashSet<>(), pkgs=new HashSet<>();
        for(int i=0;i<a.length();i++) {JSONObject x=a.getJSONObject(i); String id=x.getString("id"),pkg=x.getString("packageName"),status=x.getString("status");
            if(!id.matches("[a-z0-9-]{1,50}")|| !ids.add(id)|| !pkg.matches("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+")||!pkgs.add(pkg)||!Arrays.asList("public","experimental","restricted","discontinued").contains(status))throw new IOException("Invalid app identity");
            if(x.getString("name").length()>100 || x.getString("description").length()>3000)throw new IOException("Oversized text");
            String icon=x.optString("iconUrl");if(!icon.isEmpty()&&!safeIcon(icon))throw new IOException("Invalid artwork URL");
            JSONArray releases=x.getJSONArray("releases"); if(releases.length()>50)throw new IOException("Too many releases");
            if((status.equals("restricted")||status.equals("discontinued"))&&releases.length()>0)throw new IOException("Restricted or discontinued release leaked");
            long last=Long.MAX_VALUE;for(int j=0;j<releases.length();j++){JSONObject r=releases.getJSONObject(j);long code=r.getLong("versionCode"); if(code<=0||code>=last||!Trust.hex(r.getString("sha256"))||!Trust.hex(r.getString("certificateSha256"))||!Trust.secureHost(r.getString("apkUrl"),"github.com","apps.fordwalls.co.nz")||r.getLong("sizeBytes")<=0||r.getLong("sizeBytes")>250L*1024*1024)throw new IOException("Invalid release");last=code;r.getString("versionName");if(r.has("minSdk")&&(r.getInt("minSdk")<1||r.getInt("minSdk")>1000))throw new IOException("Invalid minimum Android version");}
        }
    }
    synchronized void accept(byte[] bytes,boolean persist) throws Exception {
        JSONObject envelope=new JSONObject(new String(bytes,StandardCharsets.UTF_8));byte[] payload=Base64.getDecoder().decode(envelope.getString("payload"));
        if(!Trust.signature(payload,envelope.getString("signature"),PUBLIC_KEY))throw new SecurityException("Catalogue signature invalid");
        JSONObject next=new JSONObject(new String(payload,StandardCharsets.UTF_8));validate(next);
        if(next.getLong("expiresAt")<=next.getLong("sequence")||next.getLong("expiresAt")-next.getLong("sequence")>7L*86400L||next.getLong("sequence")>System.currentTimeMillis()/1000L+600)throw new SecurityException("Invalid catalogue time");
        if(next.getLong("sequence")<=0||(!bundled&&next.getLong("sequence")<data.getLong("sequence")))throw new SecurityException("Catalogue rollback rejected");
        if(trusted && !bundled && next.getLong("sequence")==data.getLong("sequence") && !next.toString().equals(data.toString()))throw new SecurityException("Conflicting catalogue sequence");
        if(persist&&next.getLong("expiresAt")<=System.currentTimeMillis()/1000L)throw new SecurityException("Catalogue expired");
        if(persist){FileOutputStream out=cache.startWrite();try{out.write(bytes);cache.finishWrite(out);}catch(Exception e){cache.failWrite(out);throw e;}}
        data=next;trusted=true;bundled=false;directOffers.clear();directChecked.clear();historicalOffers.clear();historicalChecked.clear();
    }
    // The unsigned HTTPS index is only advisory for identities already authenticated
    // by the permanently signed Hub APK. It cannot add apps or change their signer.
    static String releaseRepo(JSONObject release) throws Exception {
        java.net.URI u=new java.net.URI(release.getString("apkUrl"));
        if(!Trust.secureHost(u.toString(),"github.com")||u.getRawQuery()!=null)throw new SecurityException("Release URL rejected");
        String path=u.getPath();
        if(!path.matches("/sargteapot/[A-Za-z0-9._-]+/releases/download/[A-Za-z0-9._-]+/[A-Za-z0-9._-]+\\.apk"))throw new SecurityException("Release path rejected");
        return path.split("/")[2];
    }
    synchronized void acceptPinned(byte[] bytes,boolean persist) throws Exception {
        if(baseline==null||!PUBLIC_KEY.isEmpty())throw new SecurityException("Pinned feed unavailable");
        JSONObject incoming=new JSONObject(new String(bytes,StandardCharsets.UTF_8));validate(incoming);
        long seq=incoming.getLong("sequence"),end=incoming.getLong("expiresAt"),now=System.currentTimeMillis()/1000L;
        if(seq<=0||seq>now+600||end<=seq||end-seq>7L*86400L||(persist&&end<=now))throw new SecurityException("Invalid live catalogue timestamp");
        if(pinnedFeed&&seq<data.getLong("sequence"))throw new SecurityException("Catalogue rollback rejected");
        Map<String,JSONObject> offered=new HashMap<>(),current=new HashMap<>();
        JSONArray live=incoming.getJSONArray("apps"),old=data.getJSONArray("apps"),base=baseline.getJSONArray("apps");
        for(int i=0;i<live.length();i++){JSONObject a=live.getJSONObject(i);offered.put(a.getString("packageName"),a);}
        for(int i=0;i<old.length();i++){JSONObject a=old.getJSONObject(i);current.put(a.getString("packageName"),a);}
        JSONArray merged=new JSONArray();
        for(int i=0;i<base.length();i++){
            JSONObject original=base.getJSONObject(i),a=new JSONObject(original.toString());
            JSONArray originalReleases=original.getJSONArray("releases");
            JSONObject first=originalReleases.optJSONObject(0),offer=offered.get(original.getString("packageName"));
            if(first!=null&&!SelfUpdate.isHub(original)){
                if(offer==null||!original.getString("id").equals(offer.getString("id"))||!original.getString("status").equals(offer.getString("status")))throw new SecurityException("Approved app missing or changed: "+a.getString("name"));
                JSONArray releases=offer.getJSONArray("releases");JSONObject latest=releases.optJSONObject(0);
                if(latest==null)throw new SecurityException("No verified release for "+a.getString("name"));
                String cert=first.getString("certificateSha256"),repo=releaseRepo(first);
                for(int j=0;j<releases.length();j++){
                    JSONObject r=releases.getJSONObject(j);
                    if(!cert.equals(r.getString("certificateSha256"))||!repo.equals(releaseRepo(r)))throw new SecurityException("App identity changed");
                }
                JSONObject prev=current.get(a.getString("packageName")).getJSONArray("releases").optJSONObject(0);
                long minimum=prev==null?first.getLong("versionCode"):Math.max(first.getLong("versionCode"),prev.getLong("versionCode"));
                if(latest.getLong("versionCode")<minimum)throw new SecurityException("App version rollback");
                if(prev!=null&&latest.getLong("versionCode")==prev.getLong("versionCode")&&!latest.getString("sha256").equals(prev.getString("sha256")))throw new SecurityException("APK changed without version bump");
                a.put("releases",releases);
            }
            merged.put(a);
        }
        JSONObject next=new JSONObject().put("schema",1).put("sequence",seq).put("expiresAt",end).put("apps",merged);
        if(pinnedFeed&&seq==data.getLong("sequence")&&!next.toString().equals(data.toString()))throw new SecurityException("Conflicting catalogue sequence");
        if(persist){FileOutputStream out=pinnedCache.startWrite();try{out.write(bytes);pinnedCache.finishWrite(out);}catch(Exception e){pinnedCache.failWrite(out);throw e;}}
        data=next;trusted=true;bundled=false;pinnedFeed=true;
    }
    synchronized boolean authorised(JSONObject app,JSONObject r){
        if(!channelAllows(r)||!isApprovedIdentity(app)||(!PUBLIC_KEY.isEmpty()&&!fresh()))return false;
        if(fresh()){JSONArray apps=data.optJSONArray("apps");for(int i=0;i<apps.length();i++){JSONObject a=apps.optJSONObject(i);if(!a.optString("packageName").equals(app.optString("packageName")))continue;JSONArray rs=a.optJSONArray("releases");for(int j=0;j<rs.length();j++)if(rs.optJSONObject(j).toString().equals(r.toString()))return true;}}
        String pkg=app.optString("packageName");JSONObject offer=directOffers.get(pkg);Long checked=directChecked.get(pkg);
        if(offer!=null&&checked!=null&&android.os.SystemClock.elapsedRealtime()-checked<=3600000&&offer.toString().equals(r.toString()))return true;
        JSONArray versions=historicalOffers.get(pkg);Long at=historicalChecked.get(pkg);
        if(versions!=null&&at!=null&&android.os.SystemClock.elapsedRealtime()-at<=3600000&&isApprovedIdentity(app)){for(int j=0;j<versions.length();j++)if(versions.optJSONObject(j).toString().equals(r.toString()))return true;}
        return false;
    }
    synchronized boolean isApprovedIdentity(JSONObject app){
        if(app==null||SelfUpdate.isHub(app))return false;
        JSONArray apps=data.optJSONArray("apps");
        for(int i=0;i<apps.length();i++){JSONObject a=apps.optJSONObject(i);if(!a.optString("packageName").equals(app.optString("packageName"))||!a.optString("id").equals(app.optString("id")))continue;String status=a.optString("status");return ("public".equals(status)||"experimental".equals(status))&&status.equals(app.optString("status"));}
        return false;
    }
    synchronized JSONObject historyPin(JSONObject app){
        if(!isApprovedIdentity(app))return null;
        JSONObject source=PUBLIC_KEY.isEmpty()?baseline:(fresh()?data:null);
        if(source==null)return null;
        JSONArray apps=source.optJSONArray("apps");for(int i=0;i<apps.length();i++){JSONObject a=apps.optJSONObject(i);if(a.optString("packageName").equals(app.optString("packageName"))&&a.optString("id").equals(app.optString("id")))return a.optJSONArray("releases").optJSONObject(0);}
        return null;
    }
    JSONArray versions(JSONObject app) throws Exception {
        JSONObject pin=historyPin(app);if(pin==null)throw new SecurityException("No approved signing identity for this app");
        boolean channel=includeAlpha;JSONArray remote=ReleaseCheck.history(app,pin,channel);
        synchronized(this){
            if(channel!=includeAlpha||!isApprovedIdentity(app))throw new SecurityException("Release channel changed; refresh and try again");
            historicalOffers.put(app.optString("packageName"),remote);historicalChecked.put(app.optString("packageName"),android.os.SystemClock.elapsedRealtime());
            java.util.TreeMap<Long,JSONObject> merged=new java.util.TreeMap<>(java.util.Collections.reverseOrder());
            JSONArray known=app.optJSONArray("releases");
            for(int i=0;i<known.length();i++){JSONObject r=known.optJSONObject(i);if(authorised(app,r))merged.put(r.optLong("versionCode"),r);}
            for(int i=0;i<remote.length();i++){JSONObject r=remote.optJSONObject(i),old=merged.get(r.optLong("versionCode"));if(old!=null&&!old.optString("sha256").equals(r.optString("sha256"))){historicalOffers.remove(app.optString("packageName"));historicalChecked.remove(app.optString("packageName"));throw new SecurityException("Release changed without a version bump");}merged.put(r.optLong("versionCode"),r);}
            return new JSONArray(merged.values());
        }
    }
    synchronized JSONObject latest(JSONObject app){JSONObject current=null;JSONArray releases=app.optJSONArray("releases");for(int i=0;i<releases.length();i++){JSONObject r=releases.optJSONObject(i);if(channelAllows(r)&&r.optInt("minSdk",26)<=android.os.Build.VERSION.SDK_INT){current=r;break;}}JSONObject direct=directOffers.get(app.optString("packageName"));if(direct!=null&&direct.optInt("minSdk",26)<=android.os.Build.VERSION.SDK_INT&&authorised(app,direct)&&(current==null||direct.optLong("versionCode")>=current.optLong("versionCode")))return direct;return current;}
    // Routine update discovery uses the authenticated feed, including Hub itself.
    // GitHub's unauthenticated per-repository API is not a dependency in this mode.
    synchronized JSONObject signedHubRelease(long installed,int sdk) throws Exception {
        if(PUBLIC_KEY.isEmpty()||!fresh()||bundled||pinnedFeed)throw new IOException("Signed live catalogue unavailable");
        JSONArray apps=data.getJSONArray("apps");
        for(int i=0;i<apps.length();i++){
            JSONObject a=apps.getJSONObject(i);
            if(!SelfUpdate.isHub(a))continue;
            if(!"hub".equals(a.optString("id"))||!("public".equals(a.optString("status"))||"experimental".equals(a.optString("status"))))throw new SecurityException("Hub release not authorised");
            JSONArray releases=a.getJSONArray("releases");
            if(releases.length()==0)throw new IOException("Hub release absent from signed catalogue");
            for(int j=0;j<releases.length();j++){
                JSONObject r=releases.getJSONObject(j);
                if(!SelfUpdate.eligible(a,r))throw new SecurityException("Invalid Hub release identity");
                if(UpdatePolicy.candidate(installed,r.optLong("versionCode"),sdk,r.optInt("minSdk",26),channelAllows(r)))return r;
            }
            return null;
        }
        throw new IOException("Hub absent from signed catalogue");
    }
    synchronized boolean selfAuthorised(JSONObject a,JSONObject r){
        if(r==null||!channelAllows(r)||!SelfUpdate.eligible(a,r))return false;
        if(PUBLIC_KEY.isEmpty())return true;
        if(!fresh()||bundled||pinnedFeed)return false;
        JSONArray apps=data.optJSONArray("apps");
        for(int i=0;i<apps.length();i++){
            JSONObject listed=apps.optJSONObject(i);
            if(!SelfUpdate.isHub(listed)||!"hub".equals(listed.optString("id")))continue;
            if(!"public".equals(listed.optString("status"))&&!"experimental".equals(listed.optString("status")))return false;
            JSONArray releases=listed.optJSONArray("releases");
            for(int j=0;j<releases.length();j++)if(releases.optJSONObject(j).toString().equals(r.toString()))return true;
        }
        return false;
    }
    void refreshDirect() {
        if(!UpdatePolicy.needsDirect(PUBLIC_KEY.isEmpty())){directStatus="";return;}
        JSONObject source=PUBLIC_KEY.isEmpty()?baseline:(fresh()?data:null);
        if(source==null)return;
        JSONArray apps=source.optJSONArray("apps");int ok=0,failed=0;
        for(int i=0;i<apps.length();i++){
            JSONObject a=apps.optJSONObject(i),pin=a.optJSONArray("releases").optJSONObject(0);String pkg=a.optString("packageName");
            if(pin==null||SelfUpdate.isHub(a)||!isApprovedIdentity(a))continue;
            JSONObject previous=null;
            synchronized(this){JSONArray current=data.optJSONArray("apps");for(int j=0;j<current.length();j++){JSONObject x=current.optJSONObject(j);if(pkg.equals(x.optString("packageName")))previous=latest(x);}JSONObject d=directOffers.get(pkg);if(d!=null&&(previous==null||d.optLong("versionCode")>previous.optLong("versionCode")))previous=d;}
            try{JSONObject offer=ReleaseCheck.check(a,pin,previous,includeAlpha);if(offer==null){failed++;continue;}synchronized(this){directOffers.put(pkg,offer);directChecked.put(pkg,android.os.SystemClock.elapsedRealtime());}ok++;}catch(Exception e){failed++;}
        }
        directStatus="Direct release checks: "+ok+" successful"+(failed>0?", "+failed+" unavailable":"");
    }
    synchronized boolean fresh(){return trusted&&data.optLong("expiresAt")>System.currentTimeMillis()/1000L;}
    synchronized String status(){
        String trust=fresh()?(bundled?"Verified packaged catalogue":pinnedFeed?"Live releases · pinned APK signatures":"Verified signed live catalogue"):(trusted?"Catalogue expired · installation disabled":"Staging catalogue · installation disabled");
        long sequence=trusted?data.optLong("sequence"):0;
        String published=bundled?"Packaged catalogue generated":"Catalogue updated";
        return trust+"\n"+published+": "+CatalogueTimes.format(CatalogueTimes.publishedMillis(sequence))+"\nLast checked: "+CatalogueTimes.format(lastSuccessfulCheck);
    }
    void refresh() throws Exception {
        if(PUBLIC_KEY.isEmpty()&&baseline==null)throw new IllegalStateException("Staging only — catalogue signing not configured");
        String endpoint=PUBLIC_KEY.isEmpty()?PINNED_URL:URL;
        // A unique query avoids stale shared/CDN cache entries while retaining the fixed trusted host and path.
        HttpsURLConnection c=(HttpsURLConnection)new URL(endpoint+(endpoint.contains("?")?"&":"?")+"fw_check="+System.currentTimeMillis()).openConnection();c.setConnectTimeout(12000);c.setReadTimeout(12000);c.setInstanceFollowRedirects(false);
        try{c.setUseCaches(false);c.setRequestProperty("Cache-Control","no-cache, no-store, max-age=0");c.setRequestProperty("Pragma","no-cache");if(c.getResponseCode()!=200)throw new IOException("Catalogue unavailable");try(InputStream in=c.getInputStream()){byte[] bytes=read(in,MAX);if(PUBLIC_KEY.isEmpty())acceptPinned(bytes,true);else accept(bytes,true);lastSuccessfulCheck=System.currentTimeMillis();checkPreferences.edit().putLong("lastSuccessfulCheck",lastSuccessfulCheck).apply();}}finally{c.disconnect();}
    }
}
