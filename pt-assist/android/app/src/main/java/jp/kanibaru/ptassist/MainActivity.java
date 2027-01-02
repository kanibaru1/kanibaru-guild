package jp.kanibaru.ptassist;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
 private final ExecutorService io=Executors.newSingleThreadExecutor();
 private TextView status;private Button start,arenaStart,login,logout;private EditText name,pass;
 private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
 private TextView text(String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextColor(Color.WHITE);t.setTextSize(size);return t;}
 private Button button(String s,LinearLayout p,Runnable r){Button b=new Button(this);b.setText(s);p.addView(b,new LinearLayout.LayoutParams(-1,-2));b.setOnClickListener(v->r.run());return b;}
 private SharedPreferences settings(){return getSharedPreferences("pt_display",MODE_PRIVATE);}
 @Override public void onCreate(Bundle b){super.onCreate(b);
  ScrollView sc=new ScrollView(this);LinearLayout col=new LinearLayout(this);col.setOrientation(LinearLayout.VERTICAL);col.setPadding(dp(18),dp(22),dp(18),dp(22));sc.addView(col);setContentView(sc);
  col.addView(text("🦀 かにばるPTアシスト",24));col.addView(text("ゲーム上でPTメンバーと今週の対戦情報を確認できます。ゲーム画面の読み取り・操作はしません。",14));
  name=new EditText(this);name.setHint("サイトのユーザー名");name.setSingleLine(true);col.addView(name);
  pass=new EditText(this);pass.setHint("サイトのパスワード");pass.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);pass.setSingleLine(true);col.addView(pass);
  login=button("ログイン",col,()->doLogin());logout=button("ログアウト",col,()->{stopService(new Intent(this,OverlayService.class));io.execute(()->{Api.logout(this);runOnUiThread(()->status("ログアウトしました。"));});});
  status=text("",14);col.addView(status);
  col.addView(text("小窓のサイズ",15));SeekBar size=new SeekBar(this);size.setMax(120);size.setProgress(settings().getInt("width",220)-160);col.addView(size);size.setOnSeekBarChangeListener(listener("width",160));
  col.addView(text("小窓の透明度",15));SeekBar opacity=new SeekBar(this);opacity.setMax(60);opacity.setProgress(settings().getInt("alpha",90)-40);col.addView(opacity);opacity.setOnSeekBarChangeListener(listener("alpha",40));
  start=button("PT小窓を開始",col,()->startOverlay("party"));
  arenaStart=button("対戦情報の小窓を開始",col,()->startOverlay("arena"));
  button("小窓を停止",col,()->{stopService(new Intent(this,OverlayService.class));status("小窓を停止しました。");});
  col.addView(text("小窓の見出しをドラッグして移動。PT／対戦情報で切り替え、対戦情報は1〜4戦を選択できます。−で縮小、🦀で展開、×で停止します。",13));status(Api.hasSession(this)?"保存されたログイン情報があります。":"サイトのアカウントでログインしてください。");
 }
 private SeekBar.OnSeekBarChangeListener listener(String k,int base){return new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){OverlayService.applySettings();}public void onProgressChanged(SeekBar s,int p,boolean from){if(from)settings().edit().putInt(k,base+p).apply();}};}
 private void status(String s){if(status!=null)status.setText(s);boolean logged=Api.hasSession(this);if(start!=null)start.setEnabled(logged);if(arenaStart!=null)arenaStart.setEnabled(logged);if(logout!=null)logout.setEnabled(logged);}
 private void doLogin(){String n=name.getText().toString().trim(),p=pass.getText().toString();if(n.isEmpty()||p.isEmpty()){status("ユーザー名とパスワードを入力してください。");return;}pass.setText("");login.setEnabled(false);status.setText("ログイン中…");
  io.execute(()->{String msg;try{Api.login(this,n,p);msg="ログインしました。";}catch(Exception e){msg=e.getMessage()==null?"ログインに失敗しました。":e.getMessage();}final String result=msg;runOnUiThread(()->{login.setEnabled(true);status(result);});});
 }
 private void startOverlay(String mode){
  if(!Api.hasSession(this)){status("ログインしてください。");return;}
  if(!Settings.canDrawOverlays(this)){status("他のアプリの上に表示を許可して、もう一度開始してください。");startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));return;}
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},7);
  try{startForegroundService(new Intent(this,OverlayService.class).setAction(mode));status("小窓を開始しました。ゲームを開いてください。");moveTaskToBack(true);}catch(Exception e){status("小窓を開始できませんでした。");}
 }
 @Override protected void onDestroy(){io.shutdown();super.onDestroy();}
}
