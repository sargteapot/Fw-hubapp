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
    static final String PUBLIC_KEY = BuildConfig.CATALOGUE_PUBLIC_KEY;
    static final int MAX = 1024*1024;
    final Context context;
    final AtomicFile cache;
    volatile JSONObject data;
    volatile boolean trusted=false, bundled=false;
    Catalogue(Context c) throws Exception {
        context=c; cache=new AtomicFile(new File(c.getFilesDir(),"catalogue-signed.json"));
        try(InputStream in=c.getAssets().open("catalogue.json")) {data=new JSONObject(new String(read(in,MAX),StandardCharsets.UTF_8)); validate(data);}
        // Permanent APK signing authenticates this release-only CI-verified bootstrap.
        if(BuildConfig.VERIFIED_BOOTSTRAP &&
           (c.getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)==0) {
            try(InputStream in=c.getAssets().open("verified-catalogue.json")) {
                JSONObject verified=new JSONObject(new String(read(in,MAX),StandardCharsets.UTF_8));
                validate(verified);
                if(verified.getLong("sequence")<=0 || verified.getLong("expiresAt")<=verified.getLong("sequence"))
                    throw new SecurityException("Invalid packaged catalogue");
                data=verified; trusted=true; bundled=true;
            }
        }
        if(!PUBLIC_KEY.isEmpty()) try { accept(cache.readFully(),false); } catch(Exception ignored){}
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
        data=next;trusted=true;bundled=false;
    }
    synchronized boolean fresh(){return trusted&&data.optLong("expiresAt")>System.currentTimeMillis()/1000L;}
    synchronized String status(){if(fresh())return bundled?"Verified packaged catalogue · live updates pending":"Verified live catalogue";if(trusted)return "Catalogue expired · installation disabled";return "Staging catalogue · installation disabled";}
    void refresh() throws Exception {
        if(PUBLIC_KEY.isEmpty())throw new IllegalStateException(bundled?"Live catalogue not connected yet. This build uses a verified packaged snapshot.":"Staging only — catalogue signing not configured");
        HttpsURLConnection c=(HttpsURLConnection)new URL(URL).openConnection();c.setConnectTimeout(12000);c.setReadTimeout(12000);c.setInstanceFollowRedirects(false);
        try{c.setUseCaches(false);c.setRequestProperty("Cache-Control","no-cache");if(c.getResponseCode()!=200)throw new IOException("Catalogue unavailable");try(InputStream in=c.getInputStream()){accept(read(in,MAX),true);}}finally{c.disconnect();}
    }
}
