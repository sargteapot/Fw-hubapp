package nz.co.fordwalls.hub;

import android.app.*;
import android.os.Bundle;
import android.content.*;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import androidx.core.content.FileProvider;
import org.json.*;
import java.io.File;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

public class MainActivity extends Activity {
    Catalogue catalogue; LinearLayout root,body; TextView notice; String page="Home"; boolean busy=false; String catalogueError=""; final java.util.ArrayList<String> failures=new java.util.ArrayList<>(); boolean confirmingInstall=false; final java.util.ArrayDeque<JSONObject> updateQueue=new java.util.ArrayDeque<>(); File pendingApk; JSONObject pendingApp,pendingRelease; static final int INSTALL_REQUEST=42, SAVE_APK_REQUEST=43; File exportApk; String exportHash; JSONObject selfRelease; boolean selfChecked=false; String selfError=""; final ExecutorService io=Executors.newSingleThreadExecutor();
    String browseQuery="",browseSection="all";
    final int bg=Color.rgb(16,25,35), panel=Color.rgb(23,36,49), ink=Color.rgb(243,245,248), muted=Color.rgb(169,184,201), blue=Color.rgb(21,87,166), ice=Color.rgb(128,186,255);
    @Override public void onCreate(Bundle state){super.onCreate(state); if(state!=null){browseQuery=state.getString("browseQuery","");browseSection=state.getString("browseSection","all");String saved=state.getString("browsePage","Home");if(java.util.Arrays.asList("Home","Applications","Updates","Settings").contains(saved))page=saved;} try{catalogue=new Catalogue(this);catalogue.setIncludeAlpha(getPreferences(0).getBoolean("includeAlpha",true));}catch(Exception e){new AlertDialog.Builder(this).setMessage("Catalogue could not be opened.").setPositiveButton("Close",(d,w)->finish()).show();return;} render();if(state!=null&&state.containsKey("pendingApp")){try{pendingApp=new JSONObject(state.getString("pendingApp"));pendingRelease=new JSONObject(state.getString("pendingRelease"));pendingApk=new File(getCacheDir(),"verified/"+state.getString("pendingFile"));JSONArray queue=new JSONArray(state.getString("queue","[]"));for(int i=0;i<queue.length();i++)updateQueue.add(queue.getJSONObject(i));busy=true;notice.setText("Waiting for Android installer…");}catch(Exception e){stopQueue("Previous update interrupted; retry safely");}}else if(state!=null&&state.containsKey("exportFile")){String file=state.getString("exportFile","");String hash=state.getString("exportHash","");if(file.matches("[a-fA-F0-9-]{36}\\.apk")&&Trust.hex(hash)){exportApk=new File(getCacheDir(),"verified/"+file);exportHash=hash;busy=true;notice.setText("Choose where to save the verified APK…");}}else if(getPreferences(0).getBoolean("auto",true))refresh(false);}
    @Override public void onResume(){super.onResume();if(catalogue!=null&&!busy)render();}
    @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);state.putString("browseQuery",browseQuery);state.putString("browseSection",browseSection);state.putString("browsePage",page);if(pendingApp!=null&&pendingRelease!=null&&pendingApk!=null){state.putString("pendingApp",pendingApp.toString());state.putString("pendingRelease",pendingRelease.toString());state.putString("pendingFile",pendingApk.getName());state.putString("queue",new JSONArray(updateQueue).toString());}if(exportApk!=null&&exportHash!=null){state.putString("exportFile",exportApk.getName());state.putString("exportHash",exportHash);}}
    @Override public void onDestroy(){io.shutdownNow();artIo.shutdownNow();super.onDestroy();}
    int dp(int n){return (int)(getResources().getDisplayMetrics().density*n+.5f);}
    LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout horizontal(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(0,dp(2),0,dp(2));return t;}
    TextView boldText(String s,int size,int color){TextView t=text(s,size,color);t.setTypeface(null,Typeface.BOLD);return t;}
    GradientDrawable shape(int top,int bottom,int stroke,int radius){GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{top,bottom});d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
    android.graphics.drawable.Drawable touch(int top,int bottom,int stroke,int radius){return new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x3380BAFF),shape(top,bottom,stroke,radius),null);}
    Button action(String title,boolean primary,Runnable r){Button b=new Button(this);b.setText(title);b.setTextSize(14);b.setAllCaps(false);b.setTypeface(null,Typeface.BOLD);b.setTextColor(primary?Color.WHITE:ice);b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(10),dp(8),dp(10),dp(8));b.setBackground(touch(primary?0xff2466be:0xff223449,primary?0xff164785:0xff172431,primary?0xff4b91e0:0xff38516b,16));b.setOnClickListener(v->r.run());return b;}
    Button button(String title,Runnable r){return action(title,true,r);}
    void space(LinearLayout l,int n){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(1,dp(n)));}
    void wide(LinearLayout l,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(8);l.addView(v,p);}
    void weighted(LinearLayout l,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);if(l.getChildCount()>0)p.leftMargin=dp(8);l.addView(v,p);}
    LinearLayout surface(LinearLayout parent){LinearLayout l=vertical();l.setPadding(dp(14),dp(14),dp(14),dp(14));l.setBackground(shape(0xff203449,0xff14212e,0xff38516b,22));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(12);parent.addView(l,p);return l;}
    final java.util.concurrent.ExecutorService artIo=Executors.newFixedThreadPool(2);
    ImageView artwork(String id,String pkg,int size){ImageView i=new ImageView(this);try(java.io.InputStream in=getAssets().open("icons/"+id+((id.equals("launcher")||id.equals("hub"))?".webp":".png"))){i.setImageBitmap(android.graphics.BitmapFactory.decodeStream(in));}catch(Exception e){try{i.setImageDrawable(getPackageManager().getApplicationIcon(pkg));}catch(Exception ignored){}}if(!id.equals("hub"))loadArtwork(id,i);i.setScaleType(ImageView.ScaleType.FIT_CENTER);i.setLayoutParams(new LinearLayout.LayoutParams(dp(size),dp(size)));i.setBackground(shape(0xff1b2b3d,0xff12202e,0xff3a5169,15));i.setClipToOutline(true);i.setContentDescription(null);return i;}
    void loadArtwork(String id,ImageView view){JSONArray list=catalogue.data.optJSONArray("apps");String candidate="";for(int n=0;n<list.length();n++){JSONObject a=list.optJSONObject(n);if(a.optString("id").equals(id)){candidate=a.optString("iconUrl");break;}}final String url=candidate;if(!Catalogue.safeIcon(url))return;artIo.execute(()->{try{javax.net.ssl.HttpsURLConnection conn=(javax.net.ssl.HttpsURLConnection)new java.net.URL(url).openConnection();conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(8000);conn.setReadTimeout(8000);byte[] bytes;try{if(conn.getResponseCode()!=200)return;try(java.io.InputStream in=conn.getInputStream()){bytes=Catalogue.read(in,1024*1024);}}finally{conn.disconnect();}android.graphics.BitmapFactory.Options bounds=new android.graphics.BitmapFactory.Options();bounds.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);if(bounds.outWidth<1||bounds.outHeight<1||bounds.outWidth>2048||bounds.outHeight>2048)return;android.graphics.BitmapFactory.Options opt=new android.graphics.BitmapFactory.Options();opt.inSampleSize=1;while(Math.max(bounds.outWidth,bounds.outHeight)/opt.inSampleSize>512)opt.inSampleSize*=2;android.graphics.Bitmap b=android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,opt);if(b!=null)runOnUiThread(()->{if(!isDestroyed())view.setImageBitmap(b);});}catch(Exception ignored){}});}
    boolean approved(JSONObject a){String s=a.optString("status");return s.equals("public")||s.equals("experimental");}
    boolean available(JSONObject a,PackageInfo p,JSONObject r){return approved(a)&&r!=null&&catalogue.authorised(a,r)&&compatible(r)&&(p==null||r.optLong("versionCode")>Installer.version(p));}
    boolean selfAvailable(){return selfRelease!=null&&catalogue.selfAuthorised(selfApp(),selfRelease);}
    JSONObject selfApp(){try{return SelfUpdate.app();}catch(JSONException e){throw new IllegalStateException(e);}}
    void render(){root=vertical();root.setBackground(shape(0xff15283e,0xff101923,0,0));root.setOnApplyWindowInsetsListener((v,insets)->{if(android.os.Build.VERSION.SDK_INT>=30){android.graphics.Insets i=insets.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout());v.setPadding(i.left,i.top,i.right,i.bottom);}else{v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());}return insets;});setContentView(root);
        LinearLayout mast=horizontal();mast.setPadding(dp(16),dp(12),dp(16),dp(8));mast.addView(artwork("hub",getPackageName(),42));LinearLayout brand=vertical();brand.setPadding(dp(10),0,0,0);brand.addView(boldText("FW HUB",19,ink));brand.addView(text("FORD WALLS  /  SOFTWARE",10,ice));mast.addView(brand,new LinearLayout.LayoutParams(0,-2,1));root.addView(mast);
        ScrollView scroll=new ScrollView(this);scroll.setClipToPadding(false);body=vertical();body.setPadding(dp(16),dp(6),dp(16),dp(12));scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout nav=horizontal();nav.setPadding(dp(5),dp(5),dp(5),dp(5));nav.setBackground(shape(0xff1b2d40,0xff152331,0xff3b536c,22));for(String p:new String[]{"Home","Applications","Updates","Settings"}){Button n=action(p,false,()->{if(busy)return;page=p;render();});n.setTextSize(11);n.setPadding(dp(2),dp(8),dp(2),dp(8));n.setBackground(touch(page.equals(p)?0xff285b90:0xff1b2d40,page.equals(p)?0xff21436a:0xff152331,0,15));n.setTextColor(page.equals(p)?Color.WHITE:muted);weighted(nav,n);}LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(-1,-2);np.setMargins(dp(12),dp(4),dp(12),dp(10));root.addView(nav,np);
        body.addView(boldText(page,28,ink));notice=text(busy?"Working…":catalogue.status()+(catalogue.directStatus.isEmpty()?"":"\n"+catalogue.directStatus)+(catalogueError.isEmpty()?"":"\n"+catalogueError),12,muted);body.addView(notice);space(body,10);
        if(page.equals("Settings")){settings();return;}
        JSONArray apps=catalogue.data.optJSONArray("apps");int installed=0,updates=0,total=0;
        for(int i=0;i<apps.length();i++){JSONObject a=apps.optJSONObject(i);if(SelfUpdate.isHub(a))continue;total++;PackageInfo p=Installer.installed(this,a.optString("packageName"));if(p!=null){installed++;if(available(a,p,catalogue.latest(a)))updates++;}}
        if(selfAvailable())updates++;
        if(page.equals("Home")){LinearLayout dash=surface(body);dash.addView(boldText("Your software, together.",19,ink));space(dash,8);LinearLayout stats=horizontal();for(String[] item:new String[][]{{Integer.toString(installed),"Installed"},{Integer.toString(updates),"Updates"},{Integer.toString(total),"Apps"}}){LinearLayout stat=vertical();stat.setGravity(Gravity.CENTER);stat.setPadding(dp(4),dp(6),dp(4),dp(6));stat.setBackground(shape(0xff17283a,0xff13202d,0xff31465e,14));stat.addView(boldText(item[0],24,ice));stat.addView(text(item[1],12,muted));weighted(stats,stat);}dash.addView(stats);LinearLayout act=horizontal();weighted(act,action("Check updates",true,()->refresh(true)));weighted(act,action("Update all",false,()->updateAll()));wide(dash,act);body.addView(boldText("Your applications",17,ink));space(body,8);}
        if(page.equals("Updates")){LinearLayout dash=surface(body);dash.addView(boldText(updates==0?"No known updates":updates+" available",20,ink));dash.addView(text("Android confirms each install. FW Hub updates last.",13,muted));channelControl(dash);LinearLayout act=horizontal();weighted(act,action("Check updates",false,()->refresh(true)));weighted(act,action("Update all",true,()->updateAll()));wide(dash,act);wide(dash,action("Force catalogue refresh",false,()->forceCatalogueRefresh()));dash.addView(text("Owner tools · opens the GitHub publisher",12,muted));}
        if(page.equals("Home")||page.equals("Applications")){browseApps(apps);return;}
        int count=0;for(int i=0;i<apps.length();i++){JSONObject a=apps.optJSONObject(i);if(SelfUpdate.isHub(a))continue;PackageInfo p=Installer.installed(this,a.optString("packageName"));JSONObject rel=catalogue.latest(a);if(page.equals("Updates")&&(p==null||!available(a,p,rel)))continue;card(a,p,rel);count++;}
        if(page.equals("Updates")&&selfAvailable()){LinearLayout self=surface(body);self.addView(boldText("FW Hub update",18,ink));self.addView(text("Version "+selfRelease.optString("versionName")+" · installed last in Update All",13,muted));wide(self,button("Update Hub",()->install(selfApp(),selfRelease)));count++;}
        if(count==0)body.addView(text("No verified updates listed.",15,muted));
    }
    java.util.List<String> tags(JSONObject a){
        JSONArray ar=a.optJSONArray("categories");java.util.ArrayList<String> raw=new java.util.ArrayList<>();
        if(ar!=null&&ar.length()<=12)for(int j=0;j<ar.length();j++){Object t=ar.opt(j);if(t instanceof String)raw.add((String)t);}
        return AppSearch.tags(raw);
    }
    void browseApps(JSONArray apps){
        // Keep the search field and cards alive while filtering: no network requests per keystroke.
        java.util.ArrayList<JSONObject> entries=new java.util.ArrayList<>();
        java.util.Set<String> availableTags=new java.util.HashSet<>();
        for(int i=0;i<apps.length();i++){JSONObject a=apps.optJSONObject(i);if(a==null||SelfUpdate.isHub(a))continue;entries.add(a);availableTags.addAll(tags(a));}
        java.util.List<String> sections=AppSearch.sections(availableTags);
        if(!sections.contains(browseSection))browseSection="all";
        LinearLayout filters=surface(body);
        LinearLayout searchRow=horizontal();
        EditText search=new EditText(this);search.setSingleLine(true);search.setTextSize(15);search.setTextColor(ink);search.setHintTextColor(muted);search.setHint("Search apps…");search.setContentDescription("Search applications");search.setInputType(android.text.InputType.TYPE_CLASS_TEXT);search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);search.setPadding(dp(12),dp(8),dp(12),dp(8));search.setBackground(shape(0xff17283a,0xff13202d,0xff38516b,16));search.setText(browseQuery);search.setSelection(search.length());weighted(searchRow,search);
        Button clear=action("Clear",false,()->search.setText(""));clear.setContentDescription("Clear application search");searchRow.addView(clear,new LinearLayout.LayoutParams(-2,-2));filters.addView(searchRow);
        HorizontalScrollView strip=new HorizontalScrollView(this);strip.setHorizontalScrollBarEnabled(false);LinearLayout chips=horizontal();strip.addView(chips);wide(filters,strip);
        TextView summary=text("",12,muted);wide(filters,summary);
        java.util.ArrayList<View> cards=new java.util.ArrayList<>();
        for(JSONObject a:entries){PackageInfo p=Installer.installed(this,a.optString("packageName"));card(a,p,catalogue.latest(a));cards.add(body.getChildAt(body.getChildCount()-1));}
        TextView empty=text("No matching applications. Try another category or search.",15,muted);body.addView(empty);
        java.util.ArrayList<Button> categoryButtons=new java.util.ArrayList<>();
        Runnable apply=()->{
            int shown=0;for(int n=0;n<entries.size();n++){JSONObject a=entries.get(n);boolean visible=AppSearch.matches(a.optString("name"),a.optString("description"),tags(a),browseSection,browseQuery);cards.get(n).setVisibility(visible?View.VISIBLE:View.GONE);if(visible)shown++;}
            summary.setText(shown+" of "+entries.size()+" apps");empty.setVisibility(shown==0?View.VISIBLE:View.GONE);
            for(int n=0;n<categoryButtons.size();n++){Button b=categoryButtons.get(n);boolean selected=sections.get(n).equals(browseSection);b.setTextColor(selected?Color.WHITE:ice);b.setBackground(touch(selected?0xff2466be:0xff223449,selected?0xff164785:0xff172431,0xff38516b,20));b.setSelected(selected);}
        };
        for(String section:sections){Button b=action(AppSearch.label(section),false,()->{browseSection=section;apply.run();});b.setTextSize(13);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-2,-2);cp.rightMargin=dp(6);chips.addView(b,cp);categoryButtons.add(b);}
        search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){} public void onTextChanged(CharSequence s,int start,int before,int count){browseQuery=s.toString();apply.run();} public void afterTextChanged(android.text.Editable e){}});
        search.setOnEditorActionListener((v,id,event)->{if(id!=android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH)return false;((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(),0);search.clearFocus();return true;});
        filters.setFocusableInTouchMode(true);filters.requestFocus();apply.run();
    }
    void forceCatalogueRefresh(){
        if(busy||pendingApp!=null){message("Finish the current operation first");return;}
        new AlertDialog.Builder(this).setTitle("Force catalogue refresh")
            .setMessage("Request a new signed catalogue instead of just checking the current one.\n\nThis opens the official GitHub workflow. Sign in with a Ford Walls repository account that has write access, select Run workflow on the main branch, and confirm. Once the publication succeeds, return to FW Hub and tap Check updates.\n\nNo GitHub credentials are stored in FW Hub.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Open publisher",(d,w)->{
                try{open("https://github.com/sargteapot/Fw-hubapp/actions/workflows/publish-catalogue.yml");}
                catch(ActivityNotFoundException e){message("No browser available");}
            }).show();
    }
    void channelControl(LinearLayout parent){
        Switch toggle=new Switch(this);toggle.setText("Include alpha / preview builds");toggle.setTextColor(ink);toggle.setChecked(catalogue.includeAlpha);toggle.setEnabled(!busy&&pendingApp==null);wide(parent,toggle);
        parent.addView(text(catalogue.includeAlpha?"All published stable and preview releases.":"Stable releases only. Apps without a stable release will not offer an update.",13,muted));
        toggle.setOnCheckedChangeListener((v,value)->{if(busy||pendingApp!=null)return;catalogue.setIncludeAlpha(value);getPreferences(0).edit().putBoolean("includeAlpha",value).apply();selfRelease=null;selfChecked=false;selfError="";render();refresh(false);});
    }
    void settings(){LinearLayout panel=surface(body);panel.addView(boldText("Preferences",19,ink));Switch auto=new Switch(this);auto.setText("Check for updates on launch");auto.setTextColor(ink);auto.setChecked(getPreferences(0).getBoolean("auto",true));auto.setOnCheckedChangeListener((v,b)->getPreferences(0).edit().putBoolean("auto",b).apply());wide(panel,auto);channelControl(panel);
        LinearLayout about=surface(body);about.addView(boldText("About FW Hub",19,ink));about.addView(text("Version "+BuildConfig.VERSION_NAME,14,muted));about.addView(text(selfAvailable()?"New Hub version "+selfRelease.optString("versionName"):selfChecked?(catalogue.includeAlpha?"Hub is up to date":"No newer stable Hub release"):selfError.isEmpty()?"Hub update check pending":selfError,13,ice));wide(about,action("Check for updates",false,()->refresh(true)));wide(about,action("Force catalogue refresh",false,()->forceCatalogueRefresh()));if(selfAvailable())wide(about,button("Update Hub",()->install(selfApp(),selfRelease)));wide(about,action("Send Hub feedback",false,()->feedback("FW Hub",BuildConfig.VERSION_NAME)));wide(about,action("Ford Walls website",false,()->open("https://fordwalls.co.nz/")));about.addView(text(Catalogue.PUBLIC_KEY.isEmpty()?"Live checks for approved app releases. New app discovery requires the signed catalogue.":"Live catalogue checks for new apps and releases.",13,muted));}
    void card(JSONObject a,PackageInfo p,JSONObject release){LinearLayout card=surface(body);LinearLayout title=horizontal();title.addView(artwork(a.optString("id"),a.optString("packageName"),58));LinearLayout labels=vertical();labels.setPadding(dp(12),0,0,0);labels.addView(boldText(a.optString("name"),19,ink));String status=a.optString("status");TextView chip=text(status.toUpperCase(java.util.Locale.ROOT),10,status.equals("public")?0xffa3e6c5:status.equals("restricted")?0xffd3b67d:ice);chip.setPadding(dp(9),dp(3),dp(9),dp(3));chip.setBackground(shape(0xff203d50,0xff1a2e40,0xff3b5c76,12));labels.addView(chip,new LinearLayout.LayoutParams(-2,-2));title.addView(labels,new LinearLayout.LayoutParams(0,-2,1));card.addView(title);space(card,5);java.util.ArrayList<String> categoryNames=new java.util.ArrayList<>();for(String tag:tags(a))categoryNames.add(AppSearch.label(tag));card.addView(text(android.text.TextUtils.join(" · ",categoryNames),12,ice));space(card,5);card.addView(text(a.optString("description"),14,muted));space(card,8);
        LinearLayout versions=horizontal();LinearLayout left=vertical();left.addView(text("INSTALLED",10,muted));left.addView(boldText(p==null?"Not installed":p.versionName,14,ink));weighted(versions,left);LinearLayout right=vertical();right.addView(text("VERIFIED RELEASE",10,muted));right.addView(boldText(release==null?"Not available":release.optString("versionName"),14,ice));weighted(versions,right);card.addView(versions);
        if(p!=null&&release!=null&&Installer.version(p)>release.optLong("versionCode"))card.addView(text("Your installed version is newer",12,muted));
        LinearLayout actions=horizontal();boolean offer=available(a,p,release);if(p!=null)weighted(actions,action("Open",!offer,()->{Intent intent=getPackageManager().getLaunchIntentForPackage(a.optString("packageName"));if(intent!=null)startActivity(intent);else message("No launch activity available");}));if(offer)weighted(actions,action(p==null?"Install":"Update",true,()->install(a,release)));if(status.equals("restricted"))weighted(actions,action("Access",p==null,()->open("https://apps.fordwalls.co.nz/")));weighted(actions,action("More",false,()->more(a,p,release)));wide(card,actions);
    }
    void more(JSONObject a,PackageInfo p,JSONObject release){
        java.util.ArrayList<String> options=new java.util.ArrayList<>();
        if(catalogue.historyPin(a)!=null)options.add("Choose version / downgrade");
        if(release!=null)options.add("Release history");
        options.add("Feedback");
        new AlertDialog.Builder(this).setTitle(a.optString("name")).setItems(options.toArray(new String[0]),(d,w)->{
            String selection=options.get(w);
            if(selection.equals("Choose version / downgrade"))chooseVersion(a);
            else if(selection.equals("Release history"))history(a);
            else feedback(a.optString("name"),p==null?"Not installed":p.versionName);
        }).setNegativeButton("Close",null).show();
    }
    void chooseVersion(JSONObject a){
        if(busy||pendingApp!=null)return;
        busy=true;notice.setText("Checking previous published versions…");
        io.execute(()->{
            try{
                JSONArray versions=catalogue.versions(a);
                runOnUiThread(()->{busy=false;if(isDestroyed()||isFinishing())return;render();showVersions(a,versions);});
            }catch(Exception e){runOnUiThread(()->{busy=false;if(isDestroyed()||isFinishing())return;render();new AlertDialog.Builder(this).setTitle("Version history unavailable").setMessage(e.getMessage()==null?"Check your connection and retry.":e.getMessage()).setPositiveButton("Close",null).show();});}
        });
    }
    void showVersions(JSONObject a,JSONArray versions){
        if(versions.length()==0){message("No eligible published versions in this channel");return;}
        PackageInfo installed=Installer.installed(this,a.optString("packageName"));
        long code=installed==null?0:Installer.version(installed);
        java.util.ArrayList<String> labels=new java.util.ArrayList<>();
        for(int n=0;n<versions.length();n++){
            JSONObject r=versions.optJSONObject(n);long v=r.optLong("versionCode");String label=r.optString("versionName")+" · "+(ReleaseChannel.stable(r.optString("versionName"),r.has("prerelease")&&!r.optBoolean("prerelease",true))?"Stable":"Preview");
            if(!compatible(r))label+=" · Incompatible Android";
            else if(v==code)label+=" · Installed";
            else if(v<code)label+=" · Older version";
            else if(n==0)label+=" · Latest available";
            labels.add(label);
        }
        new AlertDialog.Builder(this).setTitle(a.optString("name")+" — choose version").setItems(labels.toArray(new String[0]),(d,n)->selectVersion(a,versions.optJSONObject(n))).setNegativeButton("Close",null).show();
    }
    void selectVersion(JSONObject a,JSONObject r){
        if(r==null||!catalogue.authorised(a,r)||!compatible(r)){message("Version unavailable or incompatible; refresh and retry");return;}
        PackageInfo p=Installer.installed(this,a.optString("packageName"));long installed=p==null?0:Installer.version(p),offered=r.optLong("versionCode");
        if(offered>installed){install(a,r);return;}
        if(offered==installed){new AlertDialog.Builder(this).setTitle("Already installed").setMessage("This version is already installed. You can save a verified copy of the APK for recovery.").setNegativeButton("Close",null).setPositiveButton("Save APK",(d,w)->saveVersion(a,r)).show();return;}
        new AlertDialog.Builder(this).setTitle("Older version — downgrade").setMessage("Installed: "+p.versionName+"\nSelected: "+r.optString("versionName")+"\n\nAndroid normally blocks installing an older signed app over a newer one. Hub can verify and save the older APK, but will not uninstall anything. Export and confirm your app data backup first. A manual uninstall can erase local data, and older versions may not restore newer backups. Older builds may contain fixed security bugs.").setNegativeButton("Cancel",null).setPositiveButton("Verify & save APK",(d,w)->saveVersion(a,r)).show();
    }
    void saveVersion(JSONObject a,JSONObject r){
        if(busy||pendingApp!=null||!catalogue.authorised(a,r))return;
        busy=true;notice.setText("Verifying selected APK…");
        io.execute(()->{try{
            File apk=Installer.archive(this,a,r,catalogue);
            runOnUiThread(()->{
                if(isDestroyed()||isFinishing()){apk.delete();return;}
                exportApk=apk;exportHash=r.optString("sha256");
                try{Intent picker=new Intent(Intent.ACTION_CREATE_DOCUMENT);picker.addCategory(Intent.CATEGORY_OPENABLE);picker.setType("application/vnd.android.package-archive");picker.putExtra(Intent.EXTRA_TITLE,a.optString("name").replaceAll("[^A-Za-z0-9_-]","-")+"-"+r.optString("versionName").replaceAll("[^A-Za-z0-9_.-]","-")+".apk");startActivityForResult(picker,SAVE_APK_REQUEST);}catch(Exception e){finishExport("File picker unavailable");}
            });
        }catch(Exception e){runOnUiThread(()->{if(!isDestroyed())finishExport(e.getMessage()==null?"APK verification failed":e.getMessage());});}});
    }
    void finishExport(String msg){if(exportApk!=null)exportApk.delete();exportApk=null;exportHash=null;busy=false;if(!isDestroyed()&&!isFinishing()){render();message(msg);}}
    void exportResult(int result,Intent data){
        if(exportApk==null||result!=RESULT_OK||data==null||data.getData()==null){finishExport("Save cancelled");return;}
        final File file=exportApk;final String hash=exportHash;final Uri destination=data.getData();notice.setText("Saving verified APK…");
        io.execute(()->{String outcome;
            try{
                if(!Trust.hex(hash)||!hash.equals(Trust.sha256(file)))throw new SecurityException("APK changed");
                try(java.io.InputStream in=new java.io.FileInputStream(file);java.io.OutputStream out=getContentResolver().openOutputStream(destination,"wt")){
                    if(out==null)throw new java.io.IOException("Cannot open destination");byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)out.write(b,0,n);
                }
                outcome="Verified APK saved. No app was uninstalled.";
            }catch(Exception e){outcome="Save failed; delete any incomplete destination file and retry.";}
            final String resultMessage=outcome;runOnUiThread(()->finishExport(resultMessage));
        });
    }
    void feedback(String app,String installed){
        ScrollView scroll=new ScrollView(this);LinearLayout content=vertical();content.setPadding(dp(20),dp(10),dp(20),dp(16));scroll.addView(content);
        content.addView(text(app+" · "+installed,15,ice));
        content.addView(text("Tell me what is not working or what you would like added. No FW account is required.",14,muted));
        content.addView(boldText("Feedback type",14,ink));
        Spinner kind=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,FeedbackReport.TYPES);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);kind.setAdapter(adapter);wide(content,kind);
        EditText description=new EditText(this);description.setHint("Describe the issue or suggestion…");description.setTextColor(ink);description.setHintTextColor(muted);description.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);description.setGravity(Gravity.TOP|Gravity.START);description.setMinLines(4);description.setMaxLines(9);description.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4000)});description.setPadding(dp(12),dp(12),dp(12),dp(12));description.setBackground(shape(0xff17283a,0xff13202d,0xff38516b,14));wide(content,description);
        CheckBox diagnostics=new CheckBox(this);diagnostics.setText("Include phone model and Android version (optional)");diagnostics.setTextColor(ink);diagnostics.setChecked(false);wide(content,diagnostics);
        content.addView(text("Email to "+FeedbackReport.ADDRESS+". You can attach screenshots in your email app. Please do not include passwords, customer data or other sensitive information.",13,muted));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Application feedback").setView(scroll).setPositiveButton("Open email",null).setNeutralButton("Copy report",null).setNegativeButton("Close",null).create();
        java.util.function.Consumer<Boolean> submit=copy->{
            String desc=description.getText().toString().trim();if(desc.isEmpty()){description.setError("Please enter your feedback");return;}
            String type=kind.getSelectedItem().toString(),device=diagnostics.isChecked()?android.os.Build.MANUFACTURER+" "+android.os.Build.MODEL+" · Android "+android.os.Build.VERSION.RELEASE:"";
            String subject=FeedbackReport.subject(app,type),report=FeedbackReport.body(app,installed,BuildConfig.VERSION_NAME,type,desc,device);
            if(copy){((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("FW feedback", "To: "+FeedbackReport.ADDRESS+"\nSubject: "+subject+"\n\n"+report));message("Report copied. Paste it into an email when ready.");return;}
            Intent email=new Intent(Intent.ACTION_SENDTO,Uri.parse(FeedbackReport.mailto(subject,report)));
            email.putExtra(Intent.EXTRA_EMAIL,new String[]{FeedbackReport.ADDRESS});email.putExtra(Intent.EXTRA_SUBJECT,subject);email.putExtra(Intent.EXTRA_TEXT,report);
            try{startActivity(email);message("Review the draft and tap Send in your email app.");}catch(ActivityNotFoundException e){message("No email app found. Use Copy report instead.");}
        };
        dialog.setOnShowListener(d->{dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->submit.accept(false));dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->submit.accept(true));});
        dialog.show();
    }
    void history(JSONObject a){JSONArray releases=a.optJSONArray("releases");StringBuilder s=new StringBuilder();for(int i=0;i<releases.length();i++){JSONObject r=releases.optJSONObject(i);if(!catalogue.channelAllows(r))continue;s.append(r.optString("versionName")).append("\n").append(r.optString("notes")).append("\n\n");}new AlertDialog.Builder(this).setTitle(a.optString("name")).setMessage(s.toString()).setPositiveButton("Close",null).show();}
    void checkSelf(){try{
        PackageInfo installed=Installer.installed(this,SelfUpdate.PKG);
        if(installed==null||!SelfUpdate.PIN.equals(Installer.cert(installed)))throw new SecurityException("Hub signing identity differs");
        selfRelease=Catalogue.PUBLIC_KEY.isEmpty()?SelfUpdate.check(this,catalogue.includeAlpha):catalogue.signedHubRelease(Installer.version(installed),android.os.Build.VERSION.SDK_INT);
        selfChecked=true;selfError="";
    }catch(Exception e){selfRelease=null;selfChecked=false;selfError=e.getMessage()==null?"Hub update check unavailable":e.getMessage();}}
    void refresh(boolean manual){if(busy||pendingApp!=null)return;busy=true;notice.setText("Checking updates…");io.execute(()->{String error=null;try{catalogue.refresh();catalogueError="";}catch(Exception e){error=e.getMessage();catalogueError=catalogue.fresh()?"Live check unavailable · using last verified catalogue":"Live check unavailable · refresh required before installation";}catalogue.refreshDirect();checkSelf();String result=error;runOnUiThread(()->{busy=false;if(isFinishing()||isDestroyed())return;render();if(manual)message(result!=null?result:!selfError.isEmpty()?selfError:"Catalogue and Hub checked");});});}
    boolean compatible(JSONObject release){return release.optInt("minSdk",26)<=android.os.Build.VERSION.SDK_INT;}
    boolean installerAllowed(){if(getPackageManager().canRequestPackageInstalls())return true;try{startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));}catch(ActivityNotFoundException ignored){}message("Allow installation from FW Hub, then retry.");return false;}
    void updateAll(){if(busy||pendingApp!=null)return;busy=true;notice.setText("Checking catalogue and Hub…");io.execute(()->{try{catalogue.refresh();catalogueError="";}catch(Exception e){catalogueError=catalogue.fresh()?"Live check unavailable · using last verified catalogue":"Live check unavailable · refresh required before installation";}catalogue.refreshDirect();checkSelf();runOnUiThread(()->{busy=false;if(isFinishing()||isDestroyed())return;render();prepareQueue();});});}
    void prepareQueue(){java.util.ArrayList<JSONObject> eligible=new java.util.ArrayList<>();JSONArray apps=catalogue.data.optJSONArray("apps");for(int i=0;i<apps.length();i++){JSONObject a=apps.optJSONObject(i);if(SelfUpdate.isHub(a))continue;JSONObject r=catalogue.latest(a);PackageInfo p=Installer.installed(this,a.optString("packageName"));if(p!=null&&available(a,p,r))try{JSONObject copy=new JSONObject(a.toString());copy.put("releases",new JSONArray().put(r));eligible.add(copy);}catch(JSONException ignored){}}if(selfAvailable())try{JSONObject hub=SelfUpdate.app();hub.getJSONArray("releases").put(selfRelease);eligible.add(hub);}catch(JSONException ignored){}if(eligible.isEmpty()){message(!catalogueError.isEmpty()?catalogueError:!selfError.isEmpty()?selfError:catalogue.directStatus.contains("unavailable")?"Some release checks unavailable; try again":"No newer compatible releases in the verified catalogue");return;}if(!installerAllowed())return;new AlertDialog.Builder(this).setTitle("Update "+eligible.size()+" installed apps?").setMessage("Android confirms each update. Hub updates itself last. Failed or skipped apps are reported separately."+(selfError.isEmpty()?"":" Hub could not check its own release.")).setNegativeButton("Cancel",null).setPositiveButton("Continue",(d,w)->{updateQueue.clear();failures.clear();updateQueue.addAll(eligible);nextUpdate();}).show();}
    void nextUpdate(){JSONObject a=updateQueue.poll();if(a==null){render();if(failures.isEmpty())message("All selected updates verified");else new AlertDialog.Builder(this).setTitle("Update summary").setMessage(android.text.TextUtils.join("\n",failures)).setPositiveButton("Close",null).show();failures.clear();return;}JSONObject release=a.optJSONArray("releases").optJSONObject(0);if(release==null||!catalogue.channelAllows(release)||(SelfUpdate.isHub(a)?!catalogue.selfAuthorised(a,release):!catalogue.authorised(a,release))||!compatible(release)||!installerAllowed()){stopQueue("Update queue stopped");return;}downloadAndInstall(a,release);}
    void stopQueue(String reason){updateQueue.clear();failures.clear();confirmingInstall=false;busy=false;pendingApp=null;pendingRelease=null;if(pendingApk!=null){pendingApk.delete();pendingApk=null;}if(!isFinishing()&&!isDestroyed()){render();message(reason);}}
    void install(JSONObject a,JSONObject release){if(busy||pendingApp!=null||!catalogue.channelAllows(release)||!compatible(release)||!installerAllowed())return;new AlertDialog.Builder(this).setTitle("Verify and install?").setMessage(a.optString("name")+" · Android will ask for confirmation. Back up important app data first.").setNegativeButton("Cancel",null).setPositiveButton("Continue",(d,w)->downloadAndInstall(a,release)).show();}
    void downloadAndInstall(JSONObject a,JSONObject release){busy=true;notice.setText("Downloading and verifying "+a.optString("name")+"…");io.execute(()->{try{File apk=Installer.download(this,a,release,catalogue);runOnUiThread(()->{if(isFinishing()||isDestroyed()){apk.delete();return;}if(SelfUpdate.isHub(a)?!catalogue.selfAuthorised(a,release):!catalogue.authorised(a,release)){apk.delete();failed(a.optString("name"),"Release check expired; refresh and retry");return;}pendingApp=a;pendingRelease=release;pendingApk=apk;try{Uri u=FileProvider.getUriForFile(this,getPackageName()+".apkfiles",apk);Intent i=new Intent(Intent.ACTION_INSTALL_PACKAGE);i.setData(u);i.putExtra(Intent.EXTRA_RETURN_RESULT,true);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivityForResult(i,INSTALL_REQUEST);}catch(Exception e){failed(a.optString("name"),"Android installer unavailable");}});}catch(Exception e){runOnUiThread(()->{if(!isDestroyed())failed(a.optString("name"),e.getMessage());});}});}
    boolean installedExpected(){try{PackageInfo p=Installer.installed(this,pendingApp.getString("packageName"));return p!=null&&Installer.version(p)==pendingRelease.getLong("versionCode")&&Installer.cert(p).equals(pendingRelease.getString("certificateSha256"));}catch(Exception e){return false;}}
    void clearPending(){if(pendingApk!=null)pendingApk.delete();pendingApk=null;pendingApp=null;pendingRelease=null;busy=false;confirmingInstall=false;}
    void failed(String app,String reason){clearPending();String detail=app+": "+(reason==null?"Update failed":reason);failures.add(detail);if(!updateQueue.isEmpty()){nextUpdate();}else{render();new AlertDialog.Builder(this).setTitle("Update summary").setMessage(android.text.TextUtils.join("\n",failures)).setPositiveButton("Close",null).show();failures.clear();}}
    void verifyInstalled(int attempts,int result){if(isDestroyed()||pendingApp==null)return;if(installedExpected()){clearPending();render();if(!updateQueue.isEmpty())nextUpdate();else if(!failures.isEmpty()){new AlertDialog.Builder(this).setTitle("Update summary").setMessage(android.text.TextUtils.join("\n",failures)).setPositiveButton("Close",null).show();failures.clear();}else message("Installation verified");return;}
        if(attempts>0){new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(()->verifyInstalled(attempts-1,result),350);return;}
        failed(pendingApp.optString("name"),result==RESULT_CANCELED?"Installation cancelled or declined":"Android did not install the expected version");
    }
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==SAVE_APK_REQUEST){exportResult(result,data);return;}if(request!=INSTALL_REQUEST||pendingApp==null||confirmingInstall)return;confirmingInstall=true;verifyInstalled(12,result);}
    void message(String s){Toast.makeText(this,s==null?"Operation failed":s,Toast.LENGTH_LONG).show();}
    void open(String url){startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}
}
