package jp.kanibaru.ptassist;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import org.json.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import javax.net.ssl.HttpsURLConnection;

final class Api {
 static final String BASE="https://mjztimavjgaswmnbilmr.supabase.co";
 static final String KEY="sb_publishable_kxss0zTeKA0D5ULZXJW4FA_1qx1kzcu";
 private static final String ALIAS="kanibaru_pt_session";
 private static String access="", uid="";
 private static volatile String refresh="";
 private static long expires=0;
 static class AuthError extends IOException { AuthError(){super("ログインし直してください。");} }
 static class Forbidden extends IOException { Forbidden(){super("承認済みメンバー専用です。");} }
 static class Member { final String id,name; final String[] rounds=new String[4]; Member(String i,String n){id=i;name=n;Arrays.fill(rounds,"");} }
 static class Party { final String id,name; final boolean locked,mine; final List<Member> members; Party(String i,String n,boolean l,boolean me,List<Member> ms){id=i;name=n;locked=l;mine=me;members=ms;} }
 static class Match {
  final String monster, weakness, ecology, bonus;
  Match(JSONObject o){monster=o.optString("monster","");weakness=o.optString("weakness","");ecology=o.optString("ecology","");bonus=o.optString("weaponBonus","");}
 }
 static class Snapshot {
  final List<Party> parties; final String uid; final List<Match> matches; final String arenaError;
  Snapshot(List<Party> p,String u,List<Match> m,String e){parties=p;uid=u;matches=m;arenaError=e;}
 }
 static boolean hasSession(Context c){return !refresh.isEmpty()||!prefs(c).getString("token", "").isEmpty();}
 private static JSONObject obj(String s)throws JSONException{return new JSONObject(s);}
 private static String http(String path,String method,JSONObject body,String bearer)throws Exception{
  HttpsURLConnection con=(HttpsURLConnection)new URL(BASE+path).openConnection();
  con.setInstanceFollowRedirects(false);con.setConnectTimeout(12000);con.setReadTimeout(12000);
  con.setRequestMethod(method);con.setRequestProperty("apikey",KEY);con.setRequestProperty("Authorization","Bearer "+(bearer.isEmpty()?KEY:bearer));con.setRequestProperty("Accept","application/json");
  try{
   if(body!=null){con.setDoOutput(true);con.setRequestProperty("Content-Type","application/json");try(OutputStream out=con.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}}
   int status=con.getResponseCode();if(status==401)throw new AuthError();if(status==403)throw new Forbidden();if(status<200||status>=300)throw new IOException("通信エラー ("+status+")");
   try(InputStream in=con.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){if(out.size()+n>2000000)throw new IOException("応答が大きすぎます");out.write(buf,0,n);}return out.toString("UTF-8");}
  }finally{con.disconnect();}
 }
 private static javax.crypto.SecretKey secret()throws Exception{
  KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
  if(ks.containsAlias(ALIAS))return (javax.crypto.SecretKey)ks.getKey(ALIAS,null);
  KeyGenerator kg=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
  kg.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());return kg.generateKey();
 }
 private static SharedPreferences prefs(Context c){return c.getSharedPreferences("pt_session",Context.MODE_PRIVATE);}
 private static void persist(Context c)throws Exception{
  Cipher ci=Cipher.getInstance("AES/GCM/NoPadding");ci.init(Cipher.ENCRYPT_MODE,secret());byte[] b=ci.doFinal(refresh.getBytes(StandardCharsets.UTF_8));
  prefs(c).edit().putString("iv",Base64.encodeToString(ci.getIV(),Base64.NO_WRAP)).putString("token",Base64.encodeToString(b,Base64.NO_WRAP)).commit();
 }
 private static void load(Context c){
  if(!refresh.isEmpty())return;try{String iv=prefs(c).getString("iv",""),b=prefs(c).getString("token","");if(iv.isEmpty()||b.isEmpty())return;
   Cipher ci=Cipher.getInstance("AES/GCM/NoPadding");ci.init(Cipher.DECRYPT_MODE,secret(),new GCMParameterSpec(128,Base64.decode(iv,Base64.NO_WRAP)));refresh=new String(ci.doFinal(Base64.decode(b,Base64.NO_WRAP)),StandardCharsets.UTF_8);
  }catch(Exception e){prefs(c).edit().clear().apply();refresh="";}
 }
 private static void session(Context c,JSONObject s)throws Exception{
  String a=s.optString("access_token",""),r=s.optString("refresh_token","");if(a.isEmpty()||r.isEmpty())throw new AuthError();
  access=a;refresh=r;expires=System.currentTimeMillis()+1000L*Math.max(60,s.optLong("expires_in",3600));persist(c);
 }
 static synchronized void login(Context c,String name,String password)throws Exception{
  JSONObject out=obj(http("/functions/v1/username-auth","POST",new JSONObject().put("action","login").put("username",name).put("password",password),""));
  JSONObject sess=out.optJSONObject("session");if(sess==null||out.has("error"))throw new AuthError();session(c,sess);
  try{snapshot(c);}catch(AuthError|Forbidden e){logout(c);throw e;}
 }
 static synchronized void logout(Context c){access="";refresh="";uid="";expires=0;prefs(c).edit().clear().apply();}
 private static void ensure(Context c)throws Exception{
  load(c);if(refresh.isEmpty())throw new AuthError();if(access.isEmpty()||expires-System.currentTimeMillis()<60000){
   try{session(c,obj(http("/auth/v1/token?grant_type=refresh_token","POST",new JSONObject().put("refresh_token",refresh),"")));}
   catch(AuthError e){logout(c);throw e;}
  }
 }
 private static JSONArray get(String path)throws Exception{return new JSONArray(http("/rest/v1/"+path,"GET",null,access));}
 static synchronized Snapshot snapshot(Context c)throws Exception{
  ensure(c);uid=obj(http("/auth/v1/user","GET",null,access)).optString("id","");if(!uid.matches("[0-9a-fA-F-]{36}"))throw new AuthError();
  JSONArray self=get("profiles?select=id,approval_status&id=eq."+uid);if(self.length()!=1||!"approved".equals(self.getJSONObject(0).optString("approval_status")))throw new Forbidden();
  JSONArray ps=get("guild_parties?select=id,name,member_ids,locked_at&order=created_at.asc");
  JSONArray profiles=get("profiles?select=id,display_name&approval_status=eq.approved");
  JSONArray guests=get("guest_members?select=id,display_name");
  JSONArray rs=get("arena_rosters?select=user_id,characters");
  Map<String,String> names=new HashMap<>();Map<String,JSONArray> rounds=new HashMap<>();
  for(JSONArray arr:new JSONArray[]{profiles,guests})for(int i=0;i<arr.length();i++){JSONObject x=arr.getJSONObject(i);names.put(x.optString("id"),x.optString("display_name","未確認"));}
  for(int i=0;i<rs.length();i++){JSONObject x=rs.getJSONObject(i);rounds.put(x.optString("user_id"),x.optJSONArray("characters"));}
  List<Party> parties=new ArrayList<>();
  for(int i=0;i<ps.length();i++){JSONObject x=ps.getJSONObject(i);JSONArray ids=x.optJSONArray("member_ids");if(ids==null)continue;List<Member> ms=new ArrayList<>();Set<String> seen=new HashSet<>();boolean mine=false;
   for(int j=0;j<ids.length()&&ms.size()<4;j++){String id=ids.optString(j,"");if(id.isEmpty()||!seen.add(id))continue;Member m=new Member(id,names.getOrDefault(id,"未確認メンバー"));mine|=uid.equals(id);JSONArray rr=rounds.get(id);if(rr!=null)for(int k=0;k<4;k++)m.rounds[k]=rr.optString(k,"");ms.add(m);}
   parties.add(new Party(x.optString("id"),x.optString("name","PT"),!x.isNull("locked_at")&&x.has("locked_at"),mine,ms));
  }
  List<Match> matches=new ArrayList<>();String arenaError="";
  try{
   JSONArray rows=get("arena_monster_details?select=rounds&id=eq.1");
   JSONArray r=rows.length()==0?null:rows.getJSONObject(0).optJSONArray("rounds");
   for(int i=0;i<4;i++){JSONObject x=r==null?null:r.optJSONObject(i);matches.add(new Match(x==null?new JSONObject():x));}
  }catch(AuthError e){throw e;}catch(Forbidden e){arenaError="対戦情報の閲覧権限がありません。";}catch(Exception e){arenaError="対戦情報を取得できません。↻で再取得";}
  return new Snapshot(parties,uid,matches,arenaError);
 }
}
