package jp.kanibaru.ptassist;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

public class OverlayService extends Service {
 private static OverlayService active;private final Handler handler=new Handler(Looper.getMainLooper());
 private final ExecutorService io=Executors.newSingleThreadExecutor();private WindowManager wm;private WindowManager.LayoutParams params;private LinearLayout root;
 private boolean folded=false,busy=false,finished=false;private int round=-1,selection=-1;private String choice="",error="";private Api.Snapshot snapshot;
 private int width=220,alpha=90;private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
 private final Runnable poll=new Runnable(){public void run(){refresh();if(!finished)handler.postDelayed(this,30000);}};
 static void applySettings(){OverlayService a=active;if(a!=null)a.handler.post(()->{a.readPrefs();a.render();});}
 private SharedPreferences prefs(){return getSharedPreferences("pt_display",MODE_PRIVATE);}
 private void readPrefs(){width=Math.max(160,Math.min(280,prefs().getInt("width",220)));alpha=Math.max(40,Math.min(100,prefs().getInt("alpha",90)));}
 @Override public IBinder onBind(Intent i){return null;}
 @Override public void onCreate(){super.onCreate();active=this;readPrefs();wm=(WindowManager)getSystemService(WINDOW_SERVICE);
  NotificationManager nm=getSystemService(NotificationManager.class);nm.createNotificationChannel(new NotificationChannel("pt_overlay","PT小窓",NotificationManager.IMPORTANCE_LOW));
  PendingIntent launch=PendingIntent.getActivity(this,1,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  PendingIntent stop=PendingIntent.getService(this,2,new Intent(this,OverlayService.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  Notification n=new Notification.Builder(this,"pt_overlay").setSmallIcon(android.R.drawable.ic_menu_info_details).setContentTitle("かにばるPTアシスト").setContentText("PT小窓を表示中").setContentIntent(launch).setOngoing(true).addAction(android.R.drawable.ic_menu_close_clear_cancel,"停止",stop).build();
  startForeground(901,n);
  if(!Settings.canDrawOverlays(this)){stopSelf();return;}
  root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
  params=new WindowManager.LayoutParams(dp(width),-2,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
  params.gravity=Gravity.TOP|Gravity.LEFT;params.x=prefs().getInt("x",0);params.y=prefs().getInt("y",dp(80));params.alpha=alpha/100f;
  try{wm.addView(root,params);handler.post(()->render());handler.post(poll);}catch(RuntimeException e){stopSelf();}
 }
 @Override public int onStartCommand(Intent i,int flags,int id){if(i!=null&&"stop".equals(i.getAction()))stopSelf();return START_NOT_STICKY;}
 private GradientDrawable bg(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
 private TextView label(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(dp(4),dp(3),dp(4),dp(3));return t;}
 private TextView btn(String s,String description,Runnable act){TextView t=label(s,14,Color.WHITE);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(34));t.setMinWidth(dp(32));t.setContentDescription(description);t.setBackground(bg(0xff3c4655,7));t.setOnClickListener(v->act.run());return t;}
 private Api.Party party(){if(snapshot==null)return null;if(!choice.isEmpty()){for(Api.Party p:snapshot.parties)if(p.id.equals(choice))return p;choice="";}for(Api.Party p:snapshot.parties)if(p.mine)return p;return null;}
 private void nextParty(){if(snapshot==null||snapshot.parties.isEmpty())return;List<Api.Party> a=snapshot.parties;Api.Party p=party();int i=p==null?-1:a.indexOf(p);choice=i+1<a.size()?a.get(i+1).id:"";render();}
 private void refresh(){if(busy||finished)return;if(!Settings.canDrawOverlays(this)){stopSelf();return;}busy=true;
  io.execute(()->{Api.Snapshot data=null;String err="";boolean denied=false;try{data=Api.snapshot(this);}catch(Api.AuthError|Api.Forbidden e){err=e.getMessage();denied=true;}catch(Exception e){err="通信失敗・前回の情報";}
   Api.Snapshot result=data;String message=err;boolean hide=denied;handler.post(()->{if(finished)return;busy=false;if(result!=null)snapshot=result;else if(hide)snapshot=null;error=message;render();});});
 }
 private void render(){if(root==null||!root.isAttachedToWindow()||finished)return;root.removeAllViews();root.setPadding(dp(5),dp(4),dp(5),dp(5));root.setBackground(bg(0xff202731,12));Api.Party p=party();
  if(folded){TextView icon=btn("🦀","PT小窓を開く",()->{folded=false;render();});icon.setTextSize(20);icon.setMinHeight(dp(42));root.addView(icon);drag(icon,()->{folded=false;render();});}
  else{
   LinearLayout h=new LinearLayout(this);h.setOrientation(LinearLayout.HORIZONTAL);h.setGravity(Gravity.CENTER_VERTICAL);root.addView(h);
   TextView title=label(p==null?"かにばる PT":p.name,14,0xfff5d38b);title.setMaxLines(2);h.addView(title,new LinearLayout.LayoutParams(0,-2,1));drag(title,()->{folded=true;render();});h.addView(btn("−","アイコンに縮小",()->{folded=true;render();}));h.addView(btn("×","小窓を停止",()->stopSelf()));
   LinearLayout controls=new LinearLayout(this);controls.addView(btn("PT","次のPTに切り替え",()->nextParty()),new LinearLayout.LayoutParams(0,-2,1));controls.addView(btn(round<0?"名前":(round+1)+"戦","次のラウンド",()->{round=(round+2)%5-1;render();}),new LinearLayout.LayoutParams(0,-2,1));controls.addView(btn("↻","更新",()->refresh()));root.addView(controls);
   if(p==null)root.addView(label(error.isEmpty()?"所属PTなし・PTボタンで切替":error,12,0xffb9c9da));
   else {int j=1;for(Api.Member m:p.members){String suffix=snapshot.uid.equals(m.id)?"（自分）":"";TextView row=label((j++)+". "+m.name+suffix,13,Color.WHITE);root.addView(row);if(round>=0)root.addView(label("    "+(m.rounds[round].isEmpty()?"未登録":m.rounds[round]),11,0xffb9c9da));}
    root.addView(label(error.isEmpty()?(p.locked?"確定済み":"未確定")+"  "+p.members.size()+"/4人":error,11,0xffb9c9da));}
  }
  params.width=dp(folded?52:width);params.alpha=alpha/100f;clamp();try{wm.updateViewLayout(root,params);}catch(RuntimeException e){stopSelf();}
  root.post(()->{if(!finished&&root!=null&&root.isAttachedToWindow()){clamp();try{wm.updateViewLayout(root,params);}catch(RuntimeException ignored){}}});
 }
 private void clamp(){DisplayMetrics dm=new DisplayMetrics();wm.getDefaultDisplay().getRealMetrics(dm);int height=root==null?0:root.getMeasuredHeight();params.x=Math.max(0,Math.min(params.x,Math.max(0,dm.widthPixels-params.width)));params.y=Math.max(0,Math.min(params.y,Math.max(0,dm.heightPixels-height-dp(24))));}
 private void drag(View v,Runnable tap){v.setOnClickListener(x->tap.run());v.setOnTouchListener(new View.OnTouchListener(){float x,y;int sx,sy;boolean moved;public boolean onTouch(View view,android.view.MotionEvent e){switch(e.getActionMasked()){case MotionEvent.ACTION_DOWN:x=e.getRawX();y=e.getRawY();sx=params.x;sy=params.y;moved=false;return true;case MotionEvent.ACTION_MOVE:float dx=e.getRawX()-x,dy=e.getRawY()-y;if(Math.abs(dx)+Math.abs(dy)>dp(8))moved=true;if(moved){params.x=sx+(int)dx;params.y=sy+(int)dy;clamp();try{wm.updateViewLayout(root,params);}catch(RuntimeException ignored){}}return true;case MotionEvent.ACTION_UP:if(moved){prefs().edit().putInt("x",params.x).putInt("y",params.y).apply();}else view.performClick();return true;case MotionEvent.ACTION_CANCEL:return true;}return false;}});}
 @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);render();}
 @Override public void onDestroy(){finished=true;active=null;handler.removeCallbacksAndMessages(null);io.shutdownNow();if(root!=null&&root.isAttachedToWindow())try{wm.removeView(root);}catch(RuntimeException ignored){}root=null;stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
}
