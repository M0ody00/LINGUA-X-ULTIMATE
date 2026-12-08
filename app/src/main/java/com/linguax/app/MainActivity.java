package com.linguax.app;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.webkit.*;
import android.widget.Toast;
import java.util.Locale;
import java.util.ArrayList;
import org.json.JSONObject;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
public class MainActivity extends Activity {
private WebView view; private TextToSpeech tts; private boolean ready; private int phraseId; private String pendingExport; private ValueCallback<android.net.Uri[]> fileCallback;
@Override public void onCreate(Bundle state){super.onCreate(state);view=new WebView(this);setContentView(view);getWindow().setStatusBarColor(0xff10172a);getWindow().setNavigationBarColor(0xff10172a);WebSettings s=view.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(true);s.setBlockNetworkLoads(true);view.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return !"file:///android_asset/index.html".equals(r.getUrl().toString());}});view.setWebChromeClient(new WebChromeClient(){@Override public boolean onShowFileChooser(WebView w,ValueCallback<android.net.Uri[]> cb,FileChooserParams p){if(fileCallback!=null)fileCallback.onReceiveValue(null);fileCallback=cb;try{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("application/json");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,43);return true;}catch(Exception e){fileCallback=null;cb.onReceiveValue(null);return true;}}});view.addJavascriptInterface(new Bridge(),"Android");tts=new TextToSpeech(this,status->ready=status==TextToSpeech.SUCCESS);view.loadUrl("file:///android_asset/index.html");}
public class Bridge {
@JavascriptInterface public void speak(String text,String locale,float rate){runOnUiThread(()->{if(!ready||tts.setLanguage(Locale.forLanguageTag(locale))<0){Toast.makeText(MainActivity.this,"حزمة الصوت غير متاحة",Toast.LENGTH_LONG).show();return;}tts.setSpeechRate(rate);tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"phrase");});}
@JavascriptInterface public void recognize(String locale,int id){runOnUiThread(()->{phraseId=id;try{Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,locale);i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true);startActivityForResult(i,41);}catch(Exception e){Toast.makeText(MainActivity.this,"خدمة التعرف الصوتي غير متاحة",Toast.LENGTH_LONG).show();}});}
@JavascriptInterface public void exportData(String json){runOnUiThread(()->{pendingExport=json;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("application/json");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_TITLE,"linguax-backup.json");try{startActivityForResult(i,42);}catch(Exception e){pendingExport=null;Toast.makeText(MainActivity.this,"تعذر فتح مدير الملفات",Toast.LENGTH_LONG).show();}});}
}
@Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==43){if(fileCallback!=null){fileCallback.onReceiveValue(result==RESULT_OK&&data!=null&&data.getData()!=null?new android.net.Uri[]{data.getData()}:null);fileCallback=null;}return;}if(request==41&&result==RESULT_OK&&data!=null){ArrayList<String> a=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);if(a!=null&&!a.isEmpty())view.evaluateJavascript("speechFeedback("+JSONObject.quote(a.get(0))+","+phraseId+")",null);}if(request==42){if(result==RESULT_OK&&data!=null&&pendingExport!=null){try(OutputStream out=getContentResolver().openOutputStream(data.getData())){if(out==null)throw new Exception();out.write(pendingExport.getBytes(StandardCharsets.UTF_8));Toast.makeText(this,"تم حفظ النسخة",Toast.LENGTH_SHORT).show();}catch(Exception e){Toast.makeText(this,"تعذر حفظ النسخة",Toast.LENGTH_LONG).show();}}pendingExport=null;}}
@Override public void onBackPressed(){view.evaluateJavascript("go('home')",null);}
@Override protected void onDestroy(){if(tts!=null){tts.stop();tts.shutdown();}if(view!=null){view.removeJavascriptInterface("Android");view.destroy();}super.onDestroy();}
}