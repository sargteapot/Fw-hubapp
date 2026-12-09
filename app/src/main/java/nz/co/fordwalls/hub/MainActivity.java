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
    Catalogue catalogue; LinearLayout root,body; TextView notice; String page="Home"; boolean busy=false; final ExecutorService io=Executors.newSingleThreadExecutor();
    final int bg=Color.rgb(16,25,35), panel=Color.rgb(23,36,49), ink=Color.rgb(243,245,248), muted=Color.rgb(169,184,201), blue=Color.rgb(21,87,166), ice=Color.rgb(128,186,255);
    @Override public void onCreate(Bundle state){super.onCreate(state); try{catalogue=new Catalogue(this);}catch(Exception e){new AlertDialog.Builder(this).setMessage("Catalogue could not be opened.").setPositiveButton("Close",(d,w)->finish()).show();return;} render();if(getPreferences(0).getBoolean("auto",true)&&!Catalogue.PUBLIC_KEY.isEmpty())refresh(false);}
    @Override public void onResume(){super.onResume();if(catalogue!=null&&!busy)render();}
    @Override public void onDestroy(){io.shutdownNow();super.onDestroy();}
    int dp(int n){return (int)(getResources().getDisplayMetrics().density*n+.5f);}
    LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(0,dp(4),0,dp(4));return t;}
    Button button(String title,Runnable r){Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setMinHeight(dp(48));b.setOnClickListener(v->r.run());return b;}
    void render(){root=vertical();root.setBackgroundColor(bg);root.setOnApplyWindowInsetsListener((v,insets)->{if(android.os.Build.VERSION.SDK_INT>=30){android.graphics.Insets i=insets.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout());v.setPadding(i.left,i.top,i.right,i.bottom);}else{v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());}return insets;});setContentView(root);
        TextView mast=text("FORD WALLS   /   FW HUB",14,ice);mast.setPadding(dp(16),dp(12),dp(16),dp(5));root.addView(mast);
        ScrollView scroll=new ScrollView(this);body=vertical();body.setPadding(dp(16),dp(6),dp(16),dp(16));scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout nav=new LinearLayout(this);for(String p:new String[]{"Home","Applications","Updates","Settings"}){Button b=button(p,()->{page=p;render();});b.setTextSize(11);b.setTextColor(page.equals(p)?ice:muted);nav.addView(b,new LinearLayout.LayoutParams(0,dp(56),1));}root.addView(nav);
        TextView heading=text(page,27,ink);heading.setTypeface(null,Typeface.BOLD);body.addView(heading);notice=text(catalogue.fresh()?"Verified catalogue":"Staging catalogue · installation disabled",13,muted);body.addView(notice);
        if(page.equals("Settings")){settings();return;}
        if(page.equals("Home")){body.addView(text("Your Ford Walls applications, together.",17,ink));body.addView(button("Check catalogue",()->refresh(true)));}
        if(page.equals("Updates")){body.addView(button("Check for updates",()->refresh(true)));body.addView(text("Updates require a verified catalogue and Android approval. Update All is not enabled in this prototype.",14,muted));}
        JSONArray apps=catalogue.data.optJSONArray("apps");int count=0;
        for(int i=0;i<apps.length();i++){JSONObject a=apps.optJSONObject(i);PackageInfo p=Installer.installed(this,a.optString("packageName"));JSONObject rel=a.optJSONArray("releases").optJSONObject(0);boolean update=p!=null&&rel!=null&&rel.optLong("versionCode")>Installer.version(p);if(page.equals("Updates")&&!update)continue;card(a,p,rel);count++;}
        if(count==0)body.addView(text("No verified updates listed.",16,ink));
    }
    void settings(){Switch auto=new Switch(this);auto.setText("Check for updates on launch");auto.setTextColor(ink);auto.setChecked(getPreferences(0).getBoolean("auto",true));auto.setOnCheckedChangeListener((v,b)->getPreferences(0).edit().putBoolean("auto",b).apply());body.addView(auto);body.addView(text("Private catalogue access, scheduled checks, notifications and theme selection are planned. No account or operational data is collected.",14,muted));body.addView(button("Ford Walls website",()->open("https://fordwalls.co.nz/")));body.addView(text("Development build · 0.1.0-alpha",13,muted));}
    void card(JSONObject a,PackageInfo p,JSONObject release){LinearLayout card=vertical();GradientDrawable d=new GradientDrawable();d.setColor(panel);d.setCornerRadius(dp(12));d.setStroke(dp(1),Color.rgb(50,66,83));card.setBackground(d);card.setPadding(dp(14),dp(10),dp(14),dp(10));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(10);body.addView(card,lp);
        LinearLayout title=new LinearLayout(this);title.setGravity(Gravity.CENTER_VERTICAL);ImageView icon=new ImageView(this);try(java.io.InputStream in=getAssets().open("icons/"+a.optString("id")+".png")){icon.setImageBitmap(android.graphics.BitmapFactory.decodeStream(in));}catch(Exception ignored){try{icon.setImageDrawable(getPackageManager().getApplicationIcon(a.optString("packageName")));}catch(Exception unavailable){}}if(icon.getDrawable()!=null){LinearLayout.LayoutParams iconLp=new LinearLayout.LayoutParams(dp(48),dp(48));iconLp.rightMargin=dp(12);title.addView(icon,iconLp);}LinearLayout labels=vertical();TextView name=text(a.optString("name"),20,ink);name.setTypeface(null,Typeface.BOLD);labels.addView(name);labels.addView(text(a.optString("status").toUpperCase(java.util.Locale.ROOT),12,ice));title.addView(labels,new LinearLayout.LayoutParams(0,-2,1));card.addView(title);card.addView(text(a.optString("description"),15,muted));card.addView(text(p==null?"Not detected":"Installed · "+p.versionName,14,ink));
        if(p!=null)card.addView(button("Open",()->{Intent intent=getPackageManager().getLaunchIntentForPackage(a.optString("packageName"));if(intent!=null)startActivity(intent);else message("No launch activity available");}));
        if(release!=null){card.addView(text("Available · "+release.optString("versionName"),14,ice));card.addView(button("Release history",()->history(a)));if(catalogue.fresh()&&(p==null||release.optLong("versionCode")>Installer.version(p)))card.addView(button(p==null?"Install":"Update",()->install(a,release)));}
        else card.addView(text("Verified release not yet available in Hub",12,muted));
        if(a.optString("status").equals("restricted"))card.addView(button("Access information",()->open("https://apps.fordwalls.co.nz/")));
        card.addView(button("Feedback",()->{Intent i=new Intent(Intent.ACTION_SEND);i.setType("text/plain");i.putExtra(Intent.EXTRA_SUBJECT,"FW Hub feedback: "+a.optString("name"));i.putExtra(Intent.EXTRA_TEXT,"App: "+a.optString("name")+"\nVersion: "+(p==null?"Not installed":p.versionName)+"\nIssue or feedback:\n");startActivity(Intent.createChooser(i,"Share feedback"));}));
    }
    void history(JSONObject a){JSONArray releases=a.optJSONArray("releases");StringBuilder s=new StringBuilder();for(int i=0;i<releases.length();i++){JSONObject r=releases.optJSONObject(i);s.append(r.optString("versionName")).append("\n").append(r.optString("notes")).append("\n\n");}new AlertDialog.Builder(this).setTitle(a.optString("name")).setMessage(s.toString()).setPositiveButton("Close",null).show();}
    void refresh(boolean manual){if(busy)return;busy=true;notice.setText("Checking catalogue…");io.execute(()->{String error=null;try{catalogue.refresh();}catch(Exception e){error=e.getMessage();}String result=error;runOnUiThread(()->{busy=false;if(isFinishing()||isDestroyed())return;render();if(manual&&result!=null)message(result);});});}
    void install(JSONObject a,JSONObject release){if(busy)return;if(!getPackageManager().canRequestPackageInstalls()){startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));message("Allow installation from FW Hub, then retry.");return;}new AlertDialog.Builder(this).setTitle("Verify and install?").setMessage(a.optString("name")+" · Android will ask for confirmation. Back up important app data first.").setNegativeButton("Cancel",null).setPositiveButton("Continue",(d,w)->{busy=true;notice.setText("Downloading and verifying…");io.execute(()->{try{File apk=Installer.download(this,a,release,catalogue);runOnUiThread(()->{busy=false;if(isFinishing()||isDestroyed()){apk.delete();return;}if(!catalogue.fresh()){apk.delete();message("Catalogue expired");return;}try{Uri u=FileProvider.getUriForFile(this,getPackageName()+".apkfiles",apk);Intent i=new Intent(Intent.ACTION_VIEW);i.setDataAndType(u,"application/vnd.android.package-archive");i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(i);}catch(Exception e){message("Android installer unavailable");}render();});}catch(Exception e){runOnUiThread(()->{busy=false;if(!isDestroyed()){render();message(e.getMessage());}});}});}).show();}
    void message(String s){Toast.makeText(this,s==null?"Operation failed":s,Toast.LENGTH_LONG).show();}
    void open(String url){startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}
}
